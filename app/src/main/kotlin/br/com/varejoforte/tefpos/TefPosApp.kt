package br.com.varejoforte.tefpos

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import br.com.varejoforte.tefpos.acquirer.AcquirerGateway
import br.com.varejoforte.tefpos.acquirer.PrinterGateway
import br.com.varejoforte.tefpos.api.PosApi
import br.com.varejoforte.tefpos.dados.Banco
import br.com.varejoforte.tefpos.dados.ImpressoraTela
import br.com.varejoforte.tefpos.dados.OutboxRoom
import br.com.varejoforte.tefpos.dados.Preferencias
import br.com.varejoforte.tefpos.domain.Cobranca
import br.com.varejoforte.tefpos.domain.Outbox
import br.com.varejoforte.tefpos.sync.ReenvioWorker
import java.util.concurrent.TimeUnit

/** Injeção de dependência à mão: o app é pequeno e assim o build fica simples. */
class TefPosApp : Application() {
    lateinit var preferencias: Preferencias
    lateinit var banco: Banco
    lateinit var api: PosApi
    lateinit var credenciadora: AcquirerGateway
    lateinit var tela: ImpressoraTela
    lateinit var impressora: PrinterGateway
    lateinit var outbox: Outbox
    lateinit var cobranca: Cobranca

    override fun onCreate() {
        super.onCreate()
        preferencias = Preferencias(this)
        banco = Banco.abrir(this)
        api = PosApi({ preferencias.credenciais })
        credenciadora = Credenciadora.criar(this)
        tela = ImpressoraTela()
        impressora = Credenciadora.impressora(this, tela)
        outbox = Outbox(OutboxRoom(banco.outbox()), api, credenciadora)
        cobranca = Cobranca(api, credenciadora, outbox)

        // Reserva da outbox com o app fechado (o mínimo do Android é 15 min); com o app aberto, a fila reenvia antes.
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "reenvio",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReenvioWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }
}
