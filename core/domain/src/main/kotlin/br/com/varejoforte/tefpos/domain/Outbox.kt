package br.com.varejoforte.tefpos.domain

import br.com.varejoforte.tefpos.acquirer.AcquirerGateway
import br.com.varejoforte.tefpos.acquirer.ResultadoPagamento
import br.com.varejoforte.tefpos.acquirer.TipoPagamento
import br.com.varejoforte.tefpos.api.ApiException
import br.com.varejoforte.tefpos.api.ConcluirPedido
import br.com.varejoforte.tefpos.api.Pagamento
import br.com.varejoforte.tefpos.api.PosApi
import br.com.varejoforte.tefpos.api.VendaPedido
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * O que precisa chegar ao ERP. Grava antes de enviar e só sai daqui quando o ERP confirma (regra 2 da arquitetura):
 * se a internet cair depois de o cliente pagar, nada se perde.
 */
enum class TipoEnvio {
    /** Antes de chamar a credenciadora: se o app cair no meio, ao voltar consulta a credenciadora por este id. */
    CONSULTAR,
    PAGAMENTO_PARCIAL, CONCLUIR, REJEITAR, LIBERAR, ESTORNO, VENDA,
}

data class Envio(
    val id: String,
    val tipo: TipoEnvio,
    val ordemId: Long?,
    val corpo: String,
    val criadoEm: Long,
    val tentativas: Int = 0,
    val erro: String? = null,
    /** O ERP recusou (4xx): não adianta reenviar; fica para o operador ver. */
    val recusado: Boolean = false,
)

interface OutboxStore {
    suspend fun gravar(envio: Envio)
    suspend fun remover(id: String)

    /** Na ordem de criação. */
    suspend fun todos(): List<Envio>
}

class OutboxMemoria : OutboxStore {
    private val itens = LinkedHashMap<String, Envio>()
    override suspend fun gravar(envio: Envio) { synchronized(itens) { itens[envio.id] = envio } }
    override suspend fun remover(id: String) { synchronized(itens) { itens.remove(id) } }
    override suspend fun todos(): List<Envio> = synchronized(itens) { itens.values.sortedBy { it.criadoEm } }
}

sealed interface Entrega {
    val envio: Envio

    data class Enviado(override val envio: Envio, val resposta: Any?) : Entrega
    data class Pendente(override val envio: Envio, val erro: String) : Entrega
    data class Recusado(override val envio: Envio, val erro: ApiException) : Entrega
}

/** Corpo do CONSULTAR: o pagamento que foi pedido à credenciadora. */
@Serializable
data class PagamentoEmCurso(val id: String, val tipo: String, val centavos: Long, val parcelas: Int, val prevenda: Boolean)

@Serializable
data class Estorno(val aprovado: Boolean, val motivo: String? = null)

@Serializable
data class Motivo(val motivo: String)

class Outbox(
    private val store: OutboxStore,
    private val api: PosApi,
    private val credenciadora: AcquirerGateway,
    private val agora: () -> Long = System::currentTimeMillis,
) {
    private val json = PosApi.json
    private val trava = Mutex()

    suspend fun pendentes(): List<Envio> = store.todos()

    /** Grava e já tenta enviar. */
    suspend fun enviar(id: String, tipo: TipoEnvio, ordemId: Long?, corpo: String): Entrega = trava.withLock {
        val envio = Envio(id, tipo, ordemId, corpo, agora())
        store.gravar(envio)
        entregar(envio)
    }

    suspend fun registrarConsulta(ordemId: Long, pagamento: PagamentoEmCurso) {
        store.gravar(Envio("consulta-${pagamento.id}", TipoEnvio.CONSULTAR, ordemId, json.encodeToString(PagamentoEmCurso.serializer(), pagamento), agora()))
    }

    suspend fun encerrarConsulta(pagamentoId: String) = store.remover("consulta-$pagamentoId")

    /**
     * Reenvia o que ficou (ao abrir o app, a cada consulta da fila e quando a rede volta). Para no primeiro sem
     * conexão: o resto iria pelo mesmo caminho, e a ordem importa (as partes antes do concluir).
     */
    suspend fun reenviar(): List<Entrega> = trava.withLock {
        val feitas = mutableListOf<Entrega>()
        for (e in store.todos()) {
            if (e.recusado) continue
            val entrega = if (e.tipo == TipoEnvio.CONSULTAR) recuperar(e) ?: continue else entregar(e)
            feitas += entrega
            if (entrega is Entrega.Pendente) break
        }
        feitas
    }

    /** Descarta um recusado depois que o operador viu. */
    suspend fun descartar(id: String) = store.remover(id)

    private suspend fun entregar(e: Envio): Entrega = try {
        val resposta = when (e.tipo) {
            TipoEnvio.PAGAMENTO_PARCIAL -> api.adicionarPagamento(e.ordemId!!, json.decodeFromString(Pagamento.serializer(), e.corpo))
            TipoEnvio.CONCLUIR -> api.concluir(e.ordemId!!, json.decodeFromString(ConcluirPedido.serializer(), e.corpo))
            TipoEnvio.REJEITAR -> api.rejeitar(e.ordemId!!, json.decodeFromString(Motivo.serializer(), e.corpo).motivo)
            TipoEnvio.LIBERAR -> api.liberar(e.ordemId!!)
            TipoEnvio.ESTORNO -> json.decodeFromString(Estorno.serializer(), e.corpo).let { api.estorno(e.ordemId!!, it.aprovado, it.motivo) }
            TipoEnvio.VENDA -> api.vender(json.decodeFromString(VendaPedido.serializer(), e.corpo))
            TipoEnvio.CONSULTAR -> error("CONSULTAR não vai para a API")
        }
        store.remover(e.id)
        Entrega.Enviado(e, resposta)
    } catch (x: ApiException) {
        if (x.semConexao) {
            val atual = e.copy(tentativas = e.tentativas + 1, erro = x.message)
            store.gravar(atual)
            Entrega.Pendente(atual, x.message)
        } else {
            val atual = e.copy(tentativas = e.tentativas + 1, erro = x.message, recusado = true)
            store.gravar(atual)
            Entrega.Recusado(atual, x)
        }
    }

    /**
     * O app caiu enquanto a credenciadora cobrava. Pergunta a ela: aprovado vira o envio do pagamento; negado,
     * cancelado ou desconhecido libera a ordem. Indefinido continua esperando.
     */
    private suspend fun recuperar(e: Envio): Entrega? {
        val p = json.decodeFromString(PagamentoEmCurso.serializer(), e.corpo)
        val r = credenciadora.consultar(p.id)
        store.remover(e.id)
        return when (r) {
            is ResultadoPagamento.Indefinido -> { store.gravar(e.copy(tentativas = e.tentativas + 1, erro = r.motivo)); null }
            is ResultadoPagamento.Aprovado -> {
                val pagamento = Pagamentos.daCredenciadora(r)
                if (p.prevenda) {
                    entregarNovo(p.id, TipoEnvio.PAGAMENTO_PARCIAL, e.ordemId, json.encodeToString(Pagamento.serializer(), pagamento))
                } else {
                    entregarNovo(p.id, TipoEnvio.CONCLUIR, e.ordemId, json.encodeToString(ConcluirPedido.serializer(), ConcluirPedido(p.id, pagamento)))
                }
            }
            else -> if (p.prevenda) null else entregarNovo("liberar-${p.id}", TipoEnvio.LIBERAR, e.ordemId, "{}")
        }
    }

    private suspend fun entregarNovo(id: String, tipo: TipoEnvio, ordemId: Long?, corpo: String): Entrega {
        val envio = Envio(id, tipo, ordemId, corpo, agora())
        store.gravar(envio)
        return entregar(envio)
    }
}

object Pagamentos {
    fun daCredenciadora(r: ResultadoPagamento.Aprovado) = Pagamento(
        uuid = r.id, tipo = r.tipo.api, valor = Centavos.paraApi(r.centavos), parcelas = r.parcelas,
        bandeira = r.bandeira, nsu = r.nsu, autorizacao = r.autorizacao, credenciadora = r.credenciadora,
    )

    fun tipo(api: String?): TipoPagamento? = TipoPagamento.entries.firstOrNull { it.api == api }
}
