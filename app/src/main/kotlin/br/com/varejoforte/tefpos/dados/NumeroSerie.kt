package br.com.varejoforte.tefpos.dados

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import br.com.varejoforte.tefpos.Credenciadora

/**
 * Número de série que prende a chave ao aparelho. Nas maquininhas vem do SDK da credenciadora; no simulador (celular
 * comum) usa o ANDROID_ID, que não muda enquanto o app não for reinstalado.
 */
object NumeroSerie {
    @SuppressLint("HardwareIds", "MissingPermission")
    fun obter(context: Context): String {
        Credenciadora.numeroSerie(context)?.takeIf { it.isNotBlank() }?.let { return it }
        @Suppress("DEPRECATION")
        val serial = runCatching { if (Build.VERSION.SDK_INT >= 26) Build.getSerial() else Build.SERIAL }.getOrNull()
        if (!serial.isNullOrBlank() && serial != Build.UNKNOWN) return serial
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "desconhecido"
        return "AID-$id"
    }
}
