package br.com.varejoforte.tefpos

import android.content.Context
import br.com.varejoforte.tefpos.acquirer.AcquirerGateway
import br.com.varejoforte.tefpos.acquirer.PrinterGateway
import br.com.varejoforte.tefpos.acquirer.simulator.SimuladorCredenciadora
import br.com.varejoforte.tefpos.dados.ImpressoraTela

/** Flavor "simulador": aprova ou nega pelos centavos (,51 nega; ,52 cancela; ,53 cai no meio) e imprime na tela. */
object Credenciadora {
    fun criar(@Suppress("UNUSED_PARAMETER") context: Context): AcquirerGateway = SimuladorCredenciadora()

    fun impressora(@Suppress("UNUSED_PARAMETER") context: Context, tela: ImpressoraTela): PrinterGateway = tela

    /** Número de série do POS: nas maquininhas reais vem do SDK da credenciadora. */
    fun numeroSerie(@Suppress("UNUSED_PARAMETER") context: Context): String? = null

    val modelo: String get() = android.os.Build.MODEL
}
