package br.com.varejoforte.tefpos.domain

import br.com.varejoforte.tefpos.acquirer.AcquirerGateway
import br.com.varejoforte.tefpos.acquirer.PedidoPagamento
import br.com.varejoforte.tefpos.acquirer.ResultadoPagamento
import br.com.varejoforte.tefpos.acquirer.TipoPagamento
import br.com.varejoforte.tefpos.api.ApiException
import br.com.varejoforte.tefpos.api.ConcluirPedido
import br.com.varejoforte.tefpos.api.Ordem
import br.com.varejoforte.tefpos.api.Pagamento
import br.com.varejoforte.tefpos.api.PosApi
import java.util.UUID

sealed interface ResultadoCobranca {
    /** Pago e o ERP já sabe (ou vai saber: [entrega] pendente fica na outbox). */
    data class Pago(val pagamento: ResultadoPagamento.Aprovado, val entrega: Entrega) : ResultadoCobranca
    data class NaoPago(val motivo: String) : ResultadoCobranca

    /** O ERP não deixou pegar a ordem (outra maquininha pegou, foi cancelada) ou recusou o pagamento. */
    data class Erro(val mensagem: String) : ResultadoCobranca
}

/**
 * Cobrança de uma ordem do ERP na credenciadora (etapa 3) e parte de pré-venda (etapa 4), com as três regras contra
 * cobrança em dobro ou perdida: trava antes de cobrar, grava antes de avisar, uuid em tudo.
 */
class Cobranca(
    private val api: PosApi,
    private val credenciadora: AcquirerGateway,
    private val outbox: Outbox,
    private val novoId: () -> String = { UUID.randomUUID().toString() },
) {
    /** Cobrança do PDV web: valor e forma vêm do ERP. */
    suspend fun cobrar(ordem: Ordem, tipo: TipoPagamento = Pagamentos.tipo(ordem.forma) ?: TipoPagamento.CREDITO, parcelas: Int = ordem.parcelas): ResultadoCobranca {
        try {
            api.processar(ordem.id)
        } catch (e: ApiException) {
            return ResultadoCobranca.Erro(e.message)
        }
        return pagar(ordem.id, tipo, Centavos.daApi(ordem.falta).takeIf { it > 0 } ?: Centavos.daApi(ordem.valor), parcelas, prevenda = false, ordem.descricao)
    }

    /** Uma parte da pré-venda (a ordem já foi travada com [travar]). */
    suspend fun pagarParte(ordem: Ordem, tipo: TipoPagamento, centavos: Long, parcelas: Int = 1): ResultadoCobranca {
        val falta = Centavos.daApi(ordem.falta)
        if (centavos <= 0 || centavos > falta) return ResultadoCobranca.Erro("O valor deve ser de R$ 0,01 até ${Centavos.formatar(falta)}.")
        return pagar(ordem.id, tipo, centavos, parcelas, prevenda = true, ordem.descricao)
    }

    /** Parte em dinheiro da pré-venda: não passa pela credenciadora. */
    suspend fun parteEmDinheiro(ordem: Ordem, centavosRecebidos: Long): Entrega {
        val falta = Centavos.daApi(ordem.falta)
        val valor = minOf(centavosRecebidos, falta)
        val troco = (centavosRecebidos - valor).coerceAtLeast(0)
        val id = novoId()
        val p = Pagamento(uuid = id, tipo = "dinheiro", valor = Centavos.paraApi(valor), troco = Centavos.paraApi(troco))
        return outbox.enviar(id, TipoEnvio.PAGAMENTO_PARCIAL, ordem.id, PosApi.json.encodeToString(Pagamento.serializer(), p))
    }

    suspend fun travar(ordem: Ordem): Ordem = api.processar(ordem.id)

    /** Fecha a pré-venda (todas as partes já enviadas). */
    suspend fun concluirPrevenda(ordem: Ordem): Entrega {
        val id = novoId()
        return outbox.enviar(id, TipoEnvio.CONCLUIR, ordem.id, PosApi.json.encodeToString(ConcluirPedido.serializer(), ConcluirPedido(id)))
    }

    private suspend fun pagar(ordemId: Long, tipo: TipoPagamento, centavos: Long, parcelas: Int, prevenda: Boolean, descricao: String?): ResultadoCobranca {
        val id = novoId()
        outbox.registrarConsulta(ordemId, PagamentoEmCurso(id, tipo.api, centavos, parcelas, prevenda))
        val r = credenciadora.pagar(PedidoPagamento(id, tipo, centavos, parcelas, descricao))
        if (r is ResultadoPagamento.Indefinido) {
            return ResultadoCobranca.NaoPago("${r.motivo} A maquininha confere sozinha com a credenciadora.")
        }
        outbox.encerrarConsulta(id)
        return when (r) {
            is ResultadoPagamento.Aprovado -> {
                val pagamento = Pagamentos.daCredenciadora(r)
                val entrega = if (prevenda) {
                    outbox.enviar(id, TipoEnvio.PAGAMENTO_PARCIAL, ordemId, PosApi.json.encodeToString(Pagamento.serializer(), pagamento))
                } else {
                    outbox.enviar(id, TipoEnvio.CONCLUIR, ordemId, PosApi.json.encodeToString(ConcluirPedido.serializer(), ConcluirPedido(id, pagamento)))
                }
                ResultadoCobranca.Pago(r, entrega)
            }
            is ResultadoPagamento.Negado -> {
                // Cobrança: avisa o PDV web que foi negada. Pré-venda: segue travada, o cliente tenta outro cartão.
                if (!prevenda) outbox.enviar("rejeitar-$id", TipoEnvio.REJEITAR, ordemId, PosApi.json.encodeToString(Motivo.serializer(), Motivo(r.motivo)))
                ResultadoCobranca.NaoPago(r.motivo)
            }
            is ResultadoPagamento.Cancelado -> {
                if (!prevenda) outbox.enviar("liberar-$id", TipoEnvio.LIBERAR, ordemId, "{}")
                ResultadoCobranca.NaoPago(r.motivo)
            }
            is ResultadoPagamento.Indefinido -> error("tratado acima")
        }
    }
}
