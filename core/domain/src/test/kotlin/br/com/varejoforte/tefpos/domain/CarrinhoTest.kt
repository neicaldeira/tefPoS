package br.com.varejoforte.tefpos.domain

import br.com.varejoforte.tefpos.api.Pagamento
import br.com.varejoforte.tefpos.api.Produto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CarrinhoTest {
    private val refri = Produto(1, descricao = "Refrigerante", preco = "7.50")
    private val queijo = Produto(2, descricao = "Queijo kg", preco = "49.90", pesavel = true)

    @Test fun `centavos`() {
        assertEquals(1050, Centavos.daApi("10.50"))
        assertEquals("10.50", Centavos.paraApi(1050))
        assertEquals("R$ 1.234,56", Centavos.formatar(123456))
        assertEquals("R$ 0,05", Centavos.formatar(5))
        assertEquals(1234, Centavos.doTeclado("12a34"))
    }

    @Test fun `soma itens, pesavel arredonda como o ERP e dinheiro gera troco`() {
        var c = Carrinho().adicionar(refri).adicionar(refri).adicionar(queijo, 350) // 0,350 kg x 49,90 = 17,465 -> 17,47
        assertEquals(2, c.itens.size)
        assertEquals(1500 + 1747, c.totalCentavos)

        c = c.pagar(Pagamento("u1", "credito", "20.00"))
        assertFailsWith<IllegalArgumentException> { c.pagar(Pagamento("u2", "pix", "20.00")) }
        c = c.pagar(Pagamento("u3", "dinheiro", "50.00"))
        assertTrue(c.quitado)
        assertEquals("12.47", c.pagamentos.last().valor)
        assertEquals("37.53", c.pagamentos.last().troco)

        val api = c.paraApi("uuid-1", cpfCnpj = "123.456.789-09")
        assertEquals("2.000", api.itens.first().quantidade)
        assertEquals("0.350", api.itens.last().quantidade)
        assertEquals("12345678909", api.cpfCnpjNota)
    }
}
