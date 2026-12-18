package br.com.varejoforte.tefpos.acquirer

/** Tipo de cobrança na credenciadora. Dinheiro não passa por aqui. */
enum class TipoPagamento(val api: String) { CREDITO("credito"), DEBITO("debito"), PIX("pix"), VOUCHER("voucher") }

/**
 * Pedido de pagamento. [id] é o uuid do pagamento no tefPoS e vai como referência para a credenciadora, para
 * recuperar a transação se o app fechar no meio. Valores sempre em centavos.
 */
data class PedidoPagamento(
    val id: String,
    val tipo: TipoPagamento,
    val centavos: Long,
    val parcelas: Int = 1,
    val descricao: String? = null,
)

data class PedidoEstorno(
    val id: String,
    val centavos: Long,
    val nsu: String?,
    val autorizacao: String?,
    val tipo: TipoPagamento,
)

sealed interface ResultadoPagamento {
    val id: String

    data class Aprovado(
        override val id: String,
        val centavos: Long,
        val tipo: TipoPagamento,
        val parcelas: Int,
        val bandeira: String?,
        val nsu: String?,
        val autorizacao: String?,
        val credenciadora: String,
        /** Via do cliente pronta para imprimir, quando a credenciadora não imprime sozinha. */
        val comprovante: List<String> = emptyList(),
    ) : ResultadoPagamento

    data class Negado(override val id: String, val motivo: String) : ResultadoPagamento

    /** O operador ou o cliente desistiu na tela da credenciadora. */
    data class Cancelado(override val id: String, val motivo: String = "Cancelado na maquininha.") : ResultadoPagamento

    /** Não deu para saber o resultado (app da credenciadora fechou, sem comunicação): consultar com [AcquirerGateway.consultar]. */
    data class Indefinido(override val id: String, val motivo: String) : ResultadoPagamento
}

/** Um adaptador por credenciadora (Stone, Rede, Cielo, Getnet, Sipag...), escolhido pelo flavor do APK. */
interface AcquirerGateway {
    /** Chave da credenciadora na API (`stone`, `rede`, ..., `simulador`). */
    val codigo: String
    val nome: String

    /** Tipos que esta credenciadora cobra nesta maquininha. */
    val tipos: Set<TipoPagamento>

    suspend fun pagar(pedido: PedidoPagamento): ResultadoPagamento
    suspend fun estornar(pedido: PedidoEstorno): ResultadoPagamento

    /** Resultado de um pagamento pelo [id], para quando o app caiu no meio. Null: a credenciadora não conhece. */
    suspend fun consultar(id: String): ResultadoPagamento?
}

/** Bloco do cupom (o mesmo formato que o ERP manda em `impressao`). */
sealed interface Impressao {
    data class Texto(val conteudo: String, val alinhamento: Alinhamento = Alinhamento.ESQUERDA, val negrito: Boolean = false) : Impressao
    data class QrCode(val conteudo: String) : Impressao
    data object Linha : Impressao
    data class Avancar(val linhas: Int) : Impressao
}

enum class Alinhamento { ESQUERDA, CENTRO, DIREITA }

/** Impressora térmica da maquininha (32 colunas na maioria). */
interface PrinterGateway {
    val colunas: Int get() = 32
    suspend fun imprimir(blocos: List<Impressao>)
}
