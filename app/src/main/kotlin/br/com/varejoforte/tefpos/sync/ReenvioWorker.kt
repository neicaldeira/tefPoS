package br.com.varejoforte.tefpos.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import br.com.varejoforte.tefpos.TefPosApp
import br.com.varejoforte.tefpos.domain.Entrega

/** Reenvia a outbox em segundo plano (pagamento feito e internet que caiu antes de avisar o ERP). */
class ReenvioWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as TefPosApp
        if (app.preferencias.credenciais == null) return Result.success()
        val entregas = app.outbox.reenviar()
        return if (entregas.any { it is Entrega.Pendente }) Result.retry() else Result.success()
    }
}
