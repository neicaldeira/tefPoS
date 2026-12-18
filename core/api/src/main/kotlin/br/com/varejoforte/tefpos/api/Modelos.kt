package br.com.varejoforte.tefpos.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// Contrato da /api/pos/v1 (Varejo Forte v2, docs/POS-ANDROID.md). Valores em dinheiro chegam como texto "10.00".

@Serializable
data class Terminal(
    val id: Long,
    val nome: String,
    @SerialName("id_loja") val idLoja: Long,
    val credenciadora: String? = null,
    @SerialName("numero_serie") val numeroSerie: String? = null,
)

@Serializable
data class Loja(val id: Long, val nome: String, @SerialName("razao_social") val razaoSocial: String? = null, val cnpj: String? = null)

@Serializable
data class Recursos(val tef: Boolean = false, val prevenda: Boolean = false, val catalogo: Boolean = false)

@Serializable
data class Pix(val provedor: String = "credenciadora")

@Serializable
data class Configuracao(
    val terminal: Terminal,
    val loja: Loja,
    val recursos: Recursos = Recursos(),
    val pix: Pix = Pix(),
    @SerialName("consulta_segundos") val consultaSegundos: Int = 30,
)

@Serializable
data class AtivacaoPedido(
    val chave: String,
    @SerialName("numero_serie") val numeroSerie: String,
    val modelo: String?,
    val credenciadora: String,
    @SerialName("versao_app") val versaoApp: String,
    @SerialName("token_push") val tokenPush: String? = null,
)

@Serializable
data class AtivacaoResposta(val token: String, val terminal: Terminal, val configuracao: Configuracao)

@Serializable
data class Status(
    val terminal: Terminal,
    val ativo: Boolean,
    @SerialName("hora_servidor") val horaServidor: String? = null,
    @SerialName("configuracao_alterada_em") val configuracaoAlteradaEm: String? = null,
)

@Serializable
data class Operador(val id: Long, val nome: String)

@Serializable
data class Caixa(
    val aberto: Boolean = false,
    val id: Long? = null,
    @SerialName("aberto_em") val abertoEm: String? = null,
    @SerialName("valor_abertura") val valorAbertura: String? = null,
)

@Serializable
data class SessaoResposta(val operador: Operador, val caixa: Caixa? = null)

@Serializable
data class PagamentoOrdem(
    val uuid: String? = null,
    val tipo: String? = null,
    val valor: String,
    val parcelas: Int = 1,
    val bandeira: String? = null,
    val nsu: String? = null,
    val autorizacao: String? = null,
)

@Serializable
data class VendaResumo(val id: Long, val carrinho: String? = null, val cliente: String? = null)

@Serializable
data class Ordem(
    val id: Long,
    val tipo: String, // cobranca | prevenda | estorno
    val identificador: String? = null,
    val status: String,
    @SerialName("status_estorno") val statusEstorno: String? = null,
    val valor: String,
    val pago: String = "0.00",
    val falta: String = "0.00",
    val forma: String? = null,
    val parcelas: Int = 1,
    val descricao: String? = null,
    val venda: VendaResumo? = null,
    @SerialName("travada_por_mim") val travadaPorMim: Boolean = false,
    val pagamentos: List<PagamentoOrdem> = emptyList(),
    val mensagem: String? = null,
    @SerialName("criada_em") val criadaEm: String? = null,
)

@Serializable
data class Fila(val ordens: List<Ordem>, @SerialName("proxima_consulta_segundos") val proximaConsultaSegundos: Int = 30)

/** Pagamento aprovado na credenciadora, como vai para a API. */
@Serializable
data class Pagamento(
    val uuid: String,
    val tipo: String, // credito | debito | pix | dinheiro | voucher
    val valor: String,
    val parcelas: Int = 1,
    val troco: String? = null,
    val bandeira: String? = null,
    val nsu: String? = null,
    val autorizacao: String? = null,
    val credenciadora: String? = null,
    @SerialName("id_forma") val idForma: Long? = null,
)

@Serializable
data class ConcluirPedido(val uuid: String, val pagamento: Pagamento? = null)

@Serializable
data class Nfce(
    val status: String? = null,
    val numero: Long? = null,
    val serie: Int? = null,
    val chave: String? = null,
    val mensagem: String? = null,
)

@Serializable
data class VendaConcluida(val id: Long, val status: String? = null, val numero: Long? = null, val nfce: Nfce? = null)

@Serializable
data class ConcluirResposta(
    val ordem: Ordem,
    val estornar: Boolean = false,
    val venda: VendaConcluida? = null,
    val impressao: List<BlocoImpressao> = emptyList(),
)

/** Cupom montado no ERP (PosReceipt), em 32 colunas. */
@Serializable
data class BlocoImpressao(
    val tipo: String, // texto | qrcode | linha | avancar
    val conteudo: String? = null,
    val alinhamento: String? = null,
    val negrito: Boolean = false,
    val linhas: Int? = null,
)

@Serializable
data class Secao(val id: Long, val nome: String, @SerialName("alterado_em") val alteradoEm: String? = null)

@Serializable
data class Produto(
    val id: Long,
    val codigo: String? = null,
    val descricao: String,
    @SerialName("id_secao") val idSecao: Long? = null,
    val unidade: String? = null,
    val preco: String,
    val oferta: Boolean = false,
    val pesavel: Boolean = false,
    @SerialName("permite_alterar_preco") val permiteAlterarPreco: Boolean = false,
    val foto: String? = null,
    @SerialName("alterado_em") val alteradoEm: String? = null,
)

@Serializable
data class FormaPagamento(
    val id: Long,
    val nome: String,
    val tipo: String,
    @SerialName("max_parcelas") val maxParcelas: Int = 1,
    val troco: Boolean = false,
)

/** Página da carga (`GET /carga/{tabela}`). Produtos vêm paginados por `proximo_cursor`; seções e formas, numa página só. */
@Serializable
data class Pagina<T>(
    val registros: List<T> = emptyList(),
    val excluidos: List<Long> = emptyList(),
    @SerialName("alterado_ate") val alteradoAte: String? = null,
    @SerialName("proximo_cursor") val proximoCursor: String? = null,
)

@Serializable
data class ItemVenda(@SerialName("id_produto") val idProduto: Long, val quantidade: String)

@Serializable
data class VendaPedido(
    val uuid: String,
    val itens: List<ItemVenda>,
    val pagamentos: List<Pagamento>,
    @SerialName("cpf_cnpj_nota") val cpfCnpjNota: String? = null,
    val observacao: String? = null,
)

@Serializable
data class VendaResposta(
    val status: String, // recebida | duplicada | rejeitada
    val uuid: String? = null,
    @SerialName("id_venda") val idVenda: Long? = null,
    val numero: Long? = null,
    @SerialName("situacao_venda") val situacaoVenda: String? = null,
    val mensagem: String? = null,
    val nfce: Nfce? = null,
    val impressao: List<BlocoImpressao> = emptyList(),
)

@Serializable
internal data class Erro(val codigo: String? = null, val mensagem: String? = null)

/** Corpo livre (usado onde a resposta não importa). */
typealias Livre = JsonObject
