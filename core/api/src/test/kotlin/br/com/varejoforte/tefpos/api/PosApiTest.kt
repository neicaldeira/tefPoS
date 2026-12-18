package br.com.varejoforte.tefpos.api

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PosApiTest {
    private val servidor = MockWebServer()
    private lateinit var base: String

    @BeforeTest fun subir() { servidor.start(); base = servidor.url("/api/pos/v1").toString() }
    @AfterTest fun descer() = servidor.shutdown()

    private val configuracao = """{"terminal":{"id":7,"nome":"Entrega 1","id_loja":3,"credenciadora":"simulador","numero_serie":"SN-1"},
        "loja":{"id":3,"nome":"Loja Teste","razao_social":"Loja Teste Ltda","cnpj":"11222333000181"},
        "recursos":{"tef":true,"prevenda":true,"catalogo":false},"pix":{"provedor":"credenciadora"},"consulta_segundos":30,"campo_novo":1}"""

    @Test fun `ativacao manda a chave e devolve token e configuracao`() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"token":"tok123","terminal":{"id":7,"nome":"Entrega 1","id_loja":3},"configuracao":$configuracao}"""))
        val r = PosApi.ativar(base, AtivacaoPedido("POS-ABCD-EFGH-JKLM", "SN-1", "L400", "simulador", "0.1.0"))
        assertEquals("tok123", r.token)
        assertTrue(r.configuracao.recursos.prevenda)
        val req = servidor.takeRequest()
        assertEquals("/api/pos/v1/ativacao", req.path)
        assertNull(req.getHeader("Authorization"))
        assertTrue(req.body.readUtf8().contains("\"numero_serie\":\"SN-1\""))
    }

    @Test fun `chamadas levam token e numero de serie e erros viram ApiException`() = runTest {
        val api = PosApi({ Credenciais(base, "tok123", "SN-1") })
        servidor.enqueue(MockResponse().setBody("""{"ordens":[{"id":5,"tipo":"cobranca","status":"waiting","valor":"10.00","falta":"10.00","forma":"credito","parcelas":2,"venda":{"id":3,"carrinho":2,"cliente":null}}],"proxima_consulta_segundos":30}"""))
        servidor.enqueue(MockResponse().setResponseCode(409).setBody("""{"codigo":"ordem_em_uso","mensagem":"Outra maquininha já pegou."}"""))
        servidor.enqueue(MockResponse().setResponseCode(401).setBody("""{"codigo":"token_invalido","mensagem":"Token inválido."}"""))

        val fila = api.ordens()
        assertEquals("10.00", fila.ordens.single().falta)
        assertEquals(2L, fila.ordens.single().venda?.carrinho) // o ERP manda o carrinho como número
        val req = servidor.takeRequest()
        assertEquals("Bearer tok123", req.getHeader("Authorization"))
        assertEquals("SN-1", req.getHeader("X-POS-Serial"))

        val e = assertFailsWith<ApiException> { api.processar(5) }
        assertEquals("ordem_em_uso", e.codigo)
        assertEquals(false, e.semConexao)
        assertTrue(assertFailsWith<ApiException> { api.status() }.precisaAtivar)
    }

    @Test fun `sem servidor vira erro de conexao`() = runTest {
        servidor.shutdown()
        val e = assertFailsWith<ApiException> { PosApi({ Credenciais(base, "t", "s") }).status() }
        assertTrue(e.semConexao)
    }

    @Test fun `carga de produtos le a pagina com cursor`() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"registros":[{"id":1,"codigo":"7891","descricao":"Refrigerante","id_secao":2,"unidade":"UN","preco":"7.50","oferta":true,"pesavel":false,"permite_alterar_preco":false,"foto":null}],"excluidos":[9],"alterado_ate":"2026-12-18T10:00:00-03:00","proximo_cursor":"1"}"""))
        val p = PosApi({ Credenciais(base, "t", "s") }).produtos(desde = null, cursor = null)
        assertEquals("7.50", p.registros.single().preco)
        assertEquals("1", p.proximoCursor)
        assertEquals(listOf(9L), p.excluidos)
        assertEquals("/api/pos/v1/carga/produtos?limite=500", servidor.takeRequest().path)
    }
}
