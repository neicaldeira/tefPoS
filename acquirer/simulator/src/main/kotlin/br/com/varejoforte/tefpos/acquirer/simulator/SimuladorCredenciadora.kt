package br.com.varejoforte.tefpos.acquirer.simulator

import br.com.varejoforte.tefpos.acquirer.AcquirerGateway
import br.com.varejoforte.tefpos.acquirer.PedidoEstorno
import br.com.varejoforte.tefpos.acquirer.PedidoPagamento
import br.com.varejoforte.tefpos.acquirer.ResultadoPagamento
import br.com.varejoforte.tefpos.acquirer.TipoPagamento
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Credenciadora simulada, para desenvolver e testar sem maquininha. A regra vai pelos centavos do valor:
 * - termina em ,51: negado (saldo insuficiente)
 * - termina em ,52: cancelado pelo cliente
 * - termina em ,53: indefinido (o app "caiu"); a consulta depois diz que foi aprovado
 * - qualquer outro: aprovado
 */
class SimuladorCredenciadora(
    private val esperaMs: Long = 1500,
    private val aleatorio: Random = Random.Default,
) : AcquirerGateway {
    override val codigo = "simulador"
    override val nome = "Simulador"
    override val tipos = TipoPagamento.entries.toSet()

    private val feitos = ConcurrentHashMap<String, ResultadoPagamento>()
    private val pendentes = ConcurrentHashMap<String, PedidoPagamento>()

    override suspend fun pagar(pedido: PedidoPagamento): ResultadoPagamento {
        feitos[pedido.id]?.let { return it } // mesmo id: não cobra de novo
        require(pedido.centavos > 0) { "Valor deve ser maior que zero." }
        delay(esperaMs)
        val resultado = when (pedido.centavos % 100) {
            51L -> ResultadoPagamento.Negado(pedido.id, "Saldo insuficiente (simulado).")
            52L -> ResultadoPagamento.Cancelado(pedido.id, "Cancelado pelo cliente (simulado).")
            53L -> {
                pendentes[pedido.id] = pedido
                return ResultadoPagamento.Indefinido(pedido.id, "Sem resposta da credenciadora (simulado).")
            }
            else -> aprovado(pedido)
        }
        feitos[pedido.id] = resultado
        return resultado
    }

    override suspend fun estornar(pedido: PedidoEstorno): ResultadoPagamento {
        delay(esperaMs / 2)
        return if (pedido.centavos % 100 == 54L) {
            ResultadoPagamento.Negado(pedido.id, "Estorno recusado (simulado).")
        } else {
            ResultadoPagamento.Aprovado(pedido.id, pedido.centavos, pedido.tipo, 1, null, pedido.nsu, pedido.autorizacao, codigo,
                listOf("ESTORNO SIMULADO", "NSU ${pedido.nsu ?: "-"}"))
        }
    }

    override suspend fun consultar(id: String): ResultadoPagamento? {
        feitos[id]?.let { return it }
        val pendente = pendentes.remove(id) ?: return null
        return aprovado(pendente).also { feitos[id] = it }
    }

    private fun aprovado(p: PedidoPagamento): ResultadoPagamento.Aprovado {
        val nsu = (100000 + aleatorio.nextInt(899999)).toString()
        val bandeira = if (p.tipo == TipoPagamento.PIX) null else listOf("VISA", "MASTERCARD", "ELO")[aleatorio.nextInt(3)]
        return ResultadoPagamento.Aprovado(
            id = p.id, centavos = p.centavos, tipo = p.tipo, parcelas = p.parcelas, bandeira = bandeira, nsu = nsu,
            autorizacao = "S" + nsu.takeLast(5), credenciadora = codigo,
            comprovante = listOf("CREDENCIADORA SIMULADA", "${p.tipo.name} ${bandeira ?: ""}".trim(), "NSU $nsu", "VIA DO CLIENTE"),
        )
    }
}
