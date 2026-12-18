package br.com.varejoforte.tefpos.api

import java.net.URI
import java.net.URLDecoder

/**
 * QR Code de ativação gerado em Integrações → tefPoS: `tefpos://ativar?api=<endereço da /api/pos/v1>&chave=<chave>`.
 * Também aceita só a chave (o servidor fica o padrão) e a chave digitada com espaços ou minúsculas.
 */
data class QrAtivacao(val api: String?, val chave: String) {
    companion object {
        private val CHAVE = Regex("^POS-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}$")

        fun normalizarChave(texto: String): String {
            val limpo = texto.uppercase().filter { it.isLetterOrDigit() }
            val corpo = limpo.removePrefix("POS")
            return if (corpo.length == 12) "POS-" + corpo.chunked(4).joinToString("-") else texto.trim().uppercase()
        }

        fun chaveValida(chave: String) = CHAVE.matches(chave)

        fun ler(texto: String): QrAtivacao? {
            val t = texto.trim()
            if (t.startsWith("tefpos://", ignoreCase = true)) {
                val query = runCatching { URI(t).rawQuery }.getOrNull() ?: return null
                val p = query.split('&').mapNotNull {
                    val i = it.indexOf('=')
                    if (i <= 0) null else it.substring(0, i) to URLDecoder.decode(it.substring(i + 1), "UTF-8")
                }.toMap()
                val chave = normalizarChave(p["chave"] ?: return null)
                val api = p["api"]?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                return if (chaveValida(chave)) QrAtivacao(api, chave) else null
            }
            val chave = normalizarChave(t)
            return if (chaveValida(chave)) QrAtivacao(null, chave) else null
        }
    }
}
