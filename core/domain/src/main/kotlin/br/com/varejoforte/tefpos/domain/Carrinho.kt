package br.com.varejoforte.tefpos.domain

import br.com.varejoforte.tefpos.api.ItemVenda
import br.com.varejoforte.tefpos.api.Pagamento
import br.com.varejoforte.tefpos.api.Produto
import br.com.varejoforte.tefpos.api.VendaPedido

data class ItemCarrinho(val produto: Produto, val milesimos: Long) {
    val precoCentavos: Long get() = Centavos.daApi(produto.preco)
    val totalCentavos: Long get() = Milesimos.total(precoCentavos, milesimos)
}

/**
 * Carrinho da venda no POS. O preço mostrado é o da carga; quem vale é o do ERP (o POS manda só produto e
 * quantidade), por isso o total da resposta da API é o que vai para o cupom.
 */
data class Carrinho(val itens: List<ItemCarrinho> = emptyList(), val pagamentos: List<Pagamento> = emptyList()) {
    val totalCentavos: Long get() = itens.sumOf { it.totalCentavos }
    val pagoCentavos: Long get() = pagamentos.sumOf { Centavos.daApi(it.valor) }
    val faltaCentavos: Long get() = (totalCentavos - pagoCentavos).coerceAtLeast(0)
    val quitado: Boolean get() = itens.isNotEmpty() && faltaCentavos == 0L

    /** Soma 1 (ou [milesimos]) ao item do produto, ou inclui no fim. */
    fun adicionar(produto: Produto, milesimos: Long = 1000): Carrinho {
        require(milesimos > 0) { "Quantidade deve ser maior que zero." }
        val i = itens.indexOfFirst { it.produto.id == produto.id && !produto.pesavel }
        return if (i >= 0) {
            copy(itens = itens.toMutableList().also { it[i] = it[i].copy(milesimos = it[i].milesimos + milesimos) })
        } else {
            copy(itens = itens + ItemCarrinho(produto, milesimos))
        }
    }

    fun alterarQuantidade(indice: Int, milesimos: Long): Carrinho =
        if (milesimos <= 0) remover(indice) else copy(itens = itens.toMutableList().also { it[indice] = it[indice].copy(milesimos = milesimos) })

    fun remover(indice: Int): Carrinho = copy(itens = itens.filterIndexed { i, _ -> i != indice })

    /**
     * Pagamento recebido. Dinheiro acima do que falta vira troco (o recebido é valor + troco, como pede a API); cartão
     * e PIX nunca passam do que falta.
     */
    fun pagar(p: Pagamento): Carrinho {
        val valor = Centavos.daApi(p.valor)
        require(valor > 0) { "Valor deve ser maior que zero." }
        val falta = faltaCentavos
        val ajustado = if (p.tipo == "dinheiro" && valor > falta) {
            p.copy(valor = Centavos.paraApi(falta), troco = Centavos.paraApi(valor - falta))
        } else {
            require(valor <= falta) { "O valor passa do que falta (${Centavos.formatar(falta)})." }
            p
        }
        return copy(pagamentos = pagamentos + ajustado)
    }

    fun paraApi(uuid: String, cpfCnpj: String? = null, observacao: String? = null) = VendaPedido(
        uuid = uuid,
        itens = itens.map { ItemVenda(it.produto.id, Milesimos.paraApi(it.milesimos)) },
        pagamentos = pagamentos,
        cpfCnpjNota = cpfCnpj?.filter { it.isDigit() }?.ifEmpty { null },
        observacao = observacao?.trim()?.ifEmpty { null },
    )
}
