package br.com.varejoforte.tefpos.dados

import android.content.Context
import br.com.varejoforte.tefpos.api.Configuracao
import br.com.varejoforte.tefpos.api.Credenciais
import br.com.varejoforte.tefpos.api.Operador
import br.com.varejoforte.tefpos.api.PosApi

/** Ativação e operador, guardados no armazenamento privado do app. */
class Preferencias(context: Context) {
    private val p = context.getSharedPreferences("tefpos", Context.MODE_PRIVATE)
    private val json = PosApi.json

    @Volatile private var cache: Credenciais? = ler()

    val credenciais: Credenciais? get() = cache

    private fun ler(): Credenciais? {
        val url = p.getString("api", null) ?: return null
        val token = p.getString("token", null) ?: return null
        val serie = p.getString("serie", null) ?: return null
        return Credenciais(url, token, serie)
    }

    fun salvarAtivacao(c: Credenciais, configuracao: Configuracao) {
        p.edit().putString("api", c.baseUrl).putString("token", c.token).putString("serie", c.numeroSerie)
            .putString("configuracao", json.encodeToString(Configuracao.serializer(), configuracao)).apply()
        cache = c
    }

    var configuracao: Configuracao?
        get() = p.getString("configuracao", null)?.let { runCatching { json.decodeFromString(Configuracao.serializer(), it) }.getOrNull() }
        set(v) { p.edit().putString("configuracao", v?.let { json.encodeToString(Configuracao.serializer(), it) }).apply() }

    var operador: Operador?
        get() = p.getString("operador", null)?.let { runCatching { json.decodeFromString(Operador.serializer(), it) }.getOrNull() }
        set(v) { p.edit().putString("operador", v?.let { json.encodeToString(Operador.serializer(), it) }).apply() }

    /** Último endereço usado na ativação (para sugerir de novo). */
    var ultimaApi: String?
        get() = p.getString("ultima_api", null)
        set(v) { p.edit().putString("ultima_api", v).apply() }

    /** Chave nova, troca de aparelho ou bloqueio definitivo: volta para a ativação. */
    fun desativar() {
        p.edit().remove("token").remove("configuracao").remove("operador").apply()
        cache = null
    }
}
