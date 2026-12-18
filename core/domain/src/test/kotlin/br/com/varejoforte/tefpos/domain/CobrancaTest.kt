package br.com.varejoforte.tefpos.domain

import br.com.varejoforte.tefpos.acquirer.simulator.SimuladorCredenciadora
import br.com.varejoforte.tefpos.api.Credenciais
import br.com.varejoforte.tefpos.api.Ordem
import br.com.varejoforte.tefpos.api.PosApi
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CobrancaTest {
    private val servidor = MockWebServer()
    private lateinit var api: PosApi
    private val credenciadora = SimuladorCredenciadora(esperaMs = 0)
    private val store = OutboxMemoria()
    private lateinit var outbox: Outbox
    private lateinit var cobranca: Cobranca
    private var ids = 0

    private fun ordem(valor: String, tipo: String = "cobranca") = Ordem(5, tipo, status = "waiting", valor = valor, falta = valor, forma = "credito")
    private val ordemJson = """{"id":5,"tipo":"cobranca","status":"approved","valor":"10.00"}"""

    @BeforeTest fun subir() {
        servidor.start()
        api = PosApi({ Credenciais(servidor.url("/api/pos/v1").toString(), "t", "SN-1") })
        outbox = Outbox(store, api, credenciadora)
        cobranca = Cobranca(api, credenciadora, outbox) { "id-${++ids}" }
    }

    @AfterTest fun descer() = servidor.shutdown()

    @Test fun `aprovado trava, cobra e conclui com o pagamento`() = runTest {
        servidor.enqueue(MockResponse().setBody(ordemJson))
        servidor.enqueue(MockResponse().setBody("""{"ordem":$ordemJson,"estornar":false}"""))
        val r = assertIs<ResultadoCobranca.Pago>(cobranca.cobrar(ordem("10.00")))
        assertIs<Entrega.Enviado>(r.entrega)
        assertEquals("/api/pos/v1/ordens/5/processar", servidor.takeRequest().path)
        val concluir = servidor.takeRequest()
        assertEquals("/api/pos/v1/ordens/5/concluir", concluir.path)
        val corpo = concluir.body.readUtf8()
        assertTrue(corpo.contains("\"uuid\":\"id-1\"") && corpo.contains("\"valor\":\"10.00\"") && corpo.contains("\"tipo\":\"credito\""), corpo)
        assertTrue(store.todos().isEmpty())
    }

    @Test fun `negado avisa o ERP`() = runTest {
        servidor.enqueue(MockResponse().setBody(ordemJson))
        servidor.enqueue(MockResponse().setBody(ordemJson))
        assertIs<ResultadoCobranca.NaoPago>(cobranca.cobrar(ordem("10.51")))
        servidor.takeRequest()
        assertEquals("/api/pos/v1/ordens/5/rejeitar", servidor.takeRequest().path)
    }

    @Test fun `ordem pega por outra maquininha nao chega a cobrar`() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(409).setBody("""{"codigo":"ordem_em_uso","mensagem":"Outra maquininha já pegou."}"""))
        assertEquals(ResultadoCobranca.Erro("Outra maquininha já pegou."), cobranca.cobrar(ordem("10.00")))
        assertEquals(1, servidor.requestCount)
    }

    @Test fun `sem internet depois de pago fica na outbox e vai quando voltar`() = runTest {
        servidor.enqueue(MockResponse().setBody(ordemJson))
        servidor.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val r = assertIs<ResultadoCobranca.Pago>(cobranca.cobrar(ordem("10.00")))
        assertIs<Entrega.Pendente>(r.entrega, r.entrega.toString())
        assertEquals(TipoEnvio.CONCLUIR, store.todos().single().tipo)

        servidor.enqueue(MockResponse().setBody("""{"ordem":$ordemJson,"estornar":false}"""))
        val reenvio = outbox.reenviar()
        assertIs<Entrega.Enviado>(reenvio.single())
        assertTrue(store.todos().isEmpty())
    }

    @Test fun `app caiu no meio da cobranca, ao voltar consulta a credenciadora e conclui`() = runTest {
        servidor.enqueue(MockResponse().setBody(ordemJson))
        assertIs<ResultadoCobranca.NaoPago>(cobranca.cobrar(ordem("10.53"))) // indefinido
        assertEquals(TipoEnvio.CONSULTAR, store.todos().single().tipo)

        servidor.enqueue(MockResponse().setBody("""{"ordem":$ordemJson,"estornar":false}"""))
        val reenvio = outbox.reenviar()
        assertEquals(TipoEnvio.CONCLUIR, assertIs<Entrega.Enviado>(reenvio.single()).envio.tipo)
        servidor.takeRequest()
        assertTrue(servidor.takeRequest().body.readUtf8().contains("\"uuid\":\"id-1\""))
        assertTrue(store.todos().isEmpty())
    }

    @Test fun `prevenda em partes com dinheiro e troco e depois conclui`() = runTest {
        val pre = ordem("30.00", "prevenda")
        servidor.enqueue(MockResponse().setBody(ordemJson)) // parte em cartão
        servidor.enqueue(MockResponse().setBody(ordemJson)) // parte em dinheiro
        servidor.enqueue(MockResponse().setBody("""{"ordem":$ordemJson,"estornar":false,"impressao":[{"tipo":"texto","conteudo":"NFC-e"}]}"""))

        assertIs<ResultadoCobranca.Pago>(cobranca.pagarParte(pre, br.com.varejoforte.tefpos.acquirer.TipoPagamento.DEBITO, 1000))
        assertIs<Entrega.Enviado>(cobranca.parteEmDinheiro(pre.copy(falta = "20.00"), 5000))
        val fim = assertIs<Entrega.Enviado>(cobranca.concluirPrevenda(pre))
        assertEquals(1, (fim.resposta as br.com.varejoforte.tefpos.api.ConcluirResposta).impressao.size)

        assertEquals("/api/pos/v1/ordens/5/pagamentos", servidor.takeRequest().path)
        val dinheiro = servidor.takeRequest().body.readUtf8()
        assertTrue(dinheiro.contains("\"valor\":\"20.00\"") && dinheiro.contains("\"troco\":\"30.00\""), dinheiro)
        assertEquals("/api/pos/v1/ordens/5/concluir", servidor.takeRequest().path)
    }
}
