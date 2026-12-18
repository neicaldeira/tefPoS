package br.com.varejoforte.tefpos.domain

import br.com.varejoforte.tefpos.acquirer.TipoPagamento
import br.com.varejoforte.tefpos.acquirer.simulator.SimuladorCredenciadora
import br.com.varejoforte.tefpos.api.AtivacaoPedido
import br.com.varejoforte.tefpos.api.ConcluirResposta
import br.com.varejoforte.tefpos.api.Credenciais
import br.com.varejoforte.tefpos.api.Ordem
import br.com.varejoforte.tefpos.api.Pagamento
import br.com.varejoforte.tefpos.api.PosApi
import br.com.varejoforte.tefpos.api.VendaResposta
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Teste de ponta a ponta contra um Varejo Forte de verdade (o app sem a tela). Só roda com as variáveis abaixo, que
 * um script de preparo do ERP de teste devolve (maquininha ativada, uma cobrança do PDV web e uma pré-venda):
 *
 *   TEFPOS_E2E_API=http://127.0.0.1:8000/api/pos/v1  TEFPOS_E2E_TOKEN=...  TEFPOS_E2E_SERIE=...
 *   TEFPOS_E2E_CHAVE_NOVA=POS-...  TEFPOS_E2E_COBRANCA=1  TEFPOS_E2E_PREVENDA=2
 *   TEFPOS_E2E_USUARIO=demo.caixa  TEFPOS_E2E_SENHA=...
 */
class ErpLocalTest {
    private fun env(n: String) = System.getenv("TEFPOS_E2E_$n")

    @Test fun `app contra o ERP local`() = runBlocking {
        val base = env("API")
        assumeTrue("defina TEFPOS_E2E_API para rodar", base != null)
        base!!

        // 1. Ativação com a chave de Integrações → tefPoS
        val ativ = PosApi.ativar(base, AtivacaoPedido(env("CHAVE_NOVA"), "E2E-NOVA-" + env("CHAVE_NOVA"), "teste", "simulador", "0.2.0"))
        assertTrue(ativ.token.length > 20)
        assertTrue(ativ.configuracao.recursos.tef && ativ.configuracao.recursos.prevenda)

        val api = PosApi({ Credenciais(base, env("TOKEN"), env("SERIE")) })
        val credenciadora = SimuladorCredenciadora(esperaMs = 0)
        val outbox = Outbox(OutboxMemoria(), api, credenciadora)
        val cobranca = Cobranca(api, credenciadora, outbox)

        // 2. Fila: a cobrança do PDV web e a pré-venda
        val fila = api.ordens().ordens
        val cob = fila.single { it.id == env("COBRANCA").toLong() }
        val pre = fila.single { it.id == env("PREVENDA").toLong() }
        assertEquals("cobranca", cob.tipo)
        assertEquals("prevenda", pre.tipo)

        // 3. Cobrança do PDV web: trava, cobra no simulador e conclui
        val r = assertIs<ResultadoCobranca.Pago>(cobranca.cobrar(cob))
        val fim = assertIs<ConcluirResposta>(assertIs<Entrega.Enviado>(r.entrega).resposta)
        assertEquals("approved", fim.ordem.status)
        println("cobrança: ${fim.ordem.status} ${fim.ordem.mensagem}")

        // 4. Pré-venda: metade no crédito, o resto em dinheiro com troco, e fecha
        var ordem: Ordem = cobranca.travar(pre)
        val total = Centavos.daApi(ordem.falta)
        val metade = total / 2
        val p1 = assertIs<ResultadoCobranca.Pago>(cobranca.pagarParte(ordem, TipoPagamento.CREDITO, metade, 2))
        ordem = assertIs<Ordem>(assertIs<Entrega.Enviado>(p1.entrega).resposta)
        assertEquals(total - metade, Centavos.daApi(ordem.falta))
        ordem = assertIs<Ordem>(assertIs<Entrega.Enviado>(cobranca.parteEmDinheiro(ordem, Centavos.daApi(ordem.falta) + 1000)).resposta)
        assertEquals(0, Centavos.daApi(ordem.falta))
        val fechada = assertIs<ConcluirResposta>(assertIs<Entrega.Enviado>(cobranca.concluirPrevenda(ordem)).resposta)
        println("pré-venda: venda ${fechada.venda?.id} ${fechada.venda?.status}, nfce ${fechada.venda?.nfce}, ${fechada.impressao.size} blocos")
        assertEquals("completed", fechada.venda?.status)
        assertTrue(fechada.impressao.isNotEmpty())
        println(Cupom.comoTexto(Cupom.daApi(fechada.impressao)).joinToString("\n"))

        // 5. Venda no POS: operador, catálogo e venda em dinheiro
        val sessao = api.entrar(env("USUARIO"), env("SENHA"))
        println("operador ${sessao.operador.nome}, caixa ${sessao.caixa}")
        if (sessao.caixa?.aberto != true) api.abrirCaixa("0.00")
        val produto = api.produtos(null, null, 50).registros.first { !it.pesavel && Centavos.daApi(it.preco) > 0 }
        assertTrue(api.secoes().registros.isNotEmpty() || produto.idSecao == null)
        assertTrue(api.formasPagamento().registros.any { it.tipo == "dinheiro" })
        val carrinho = Carrinho().adicionar(produto).adicionar(produto)
            .pagar(Pagamento(UUID.randomUUID().toString(), "dinheiro", Centavos.paraApi(Centavos.daApi(produto.preco) * 2 + 500)))
        val venda = assertIs<VendaResposta>(
            assertIs<Entrega.Enviado>(outbox.enviar(UUID.randomUUID().toString().let { it }, TipoEnvio.VENDA, null,
                PosApi.json.encodeToString(br.com.varejoforte.tefpos.api.VendaPedido.serializer(), carrinho.paraApi(UUID.randomUUID().toString())))).resposta,
        )
        println("venda no POS: ${venda.status} ${venda.numero} ${venda.mensagem} nfce=${venda.nfce}")
        assertEquals("recebida", venda.status)
        assertTrue(venda.impressao.isNotEmpty())
        api.sair()
    }
}
