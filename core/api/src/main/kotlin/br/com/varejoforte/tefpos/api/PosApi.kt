package br.com.varejoforte.tefpos.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Erro devolvido pela API (`{codigo, mensagem}`) ou falha de rede (`status = 0`). */
class ApiException(val status: Int, val codigo: String, override val message: String) : Exception(message) {
    /** Sem resposta do servidor: dá para tentar de novo com o mesmo uuid. */
    val semConexao: Boolean get() = status == 0 || status >= 500

    /** O token não vale mais (chave nova, troca de aparelho): o app volta para a ativação. */
    val precisaAtivar: Boolean get() = status == 401 && codigo == "token_invalido" || codigo == "serial_divergente"
}

/** Credenciais da maquininha depois da ativação. */
data class Credenciais(val baseUrl: String, val token: String, val numeroSerie: String)

/**
 * Cliente da `/api/pos/v1` do Varejo Forte. Toda chamada que grava leva um uuid gerado aqui: reenviar não duplica.
 * [credenciais] é lido a cada chamada, para o app trocar o token sem recriar o cliente.
 */
class PosApi(
    private val credenciais: () -> Credenciais?,
    private val http: OkHttpClient = padrao(),
) {
    companion object {
        // isLenient: aceita número onde o modelo espera texto e vice-versa (ex.: carrinho); coerceInputValues: null vira o padrão.
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true; isLenient = true; coerceInputValues = true }
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun padrao(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS) // concluir pré-venda pode esperar a SEFAZ
            .build()

        /** Ativação: única rota sem token. */
        suspend fun ativar(baseUrl: String, pedido: AtivacaoPedido, http: OkHttpClient = padrao()): AtivacaoResposta =
            executar(http, montar(baseUrl, "ativacao", null).post(corpo(AtivacaoPedido.serializer(), pedido)).build(), AtivacaoResposta.serializer())

        private fun montar(baseUrl: String, caminho: String, c: Credenciais?, query: Map<String, String?> = emptyMap()): Request.Builder {
            val url = (baseUrl.trimEnd('/') + "/" + caminho).toHttpUrl().newBuilder()
            query.forEach { (k, v) -> if (v != null) url.addQueryParameter(k, v) }
            val b = Request.Builder().url(url.build()).header("Accept", "application/json")
            if (c != null) b.header("Authorization", "Bearer ${c.token}").header("X-POS-Serial", c.numeroSerie)
            return b
        }

        private fun <T> corpo(s: KSerializer<T>, v: T) = json.encodeToString(s, v).toRequestBody(JSON)

        private suspend fun <T> executar(http: OkHttpClient, req: Request, s: KSerializer<T>): T = withContext(Dispatchers.IO) {
            val resposta = try {
                http.newCall(req).execute()
            } catch (e: IOException) {
                throw ApiException(0, "sem_conexao", "Sem conexão com o servidor (${e.message ?: e.javaClass.simpleName}).")
            }
            resposta.use { r ->
                val texto = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    val erro = runCatching { json.decodeFromString(Erro.serializer(), texto) }.getOrNull()
                    throw ApiException(r.code, erro?.codigo ?: "http_${r.code}", erro?.mensagem ?: "O servidor respondeu ${r.code}.")
                }
                try {
                    json.decodeFromString(s, texto)
                } catch (e: Exception) {
                    System.err.println("tefPoS: resposta inesperada de ${req.url.encodedPath}: ${e.message}")
                    // Pode ter gravado no ERP e a resposta se perdeu: trata como sem conexão (reenviar com o mesmo uuid é seguro).
                    throw ApiException(0, "resposta_invalida", "Resposta inesperada do servidor.")
                }
            }
        }
    }

    private fun creds() = credenciais() ?: throw ApiException(401, "token_invalido", "Maquininha não ativada.")

    private suspend fun <T> get(caminho: String, s: KSerializer<T>, query: Map<String, String?> = emptyMap()): T {
        val c = creds()
        return executar(http, montar(c.baseUrl, caminho, c, query).get().build(), s)
    }

    private suspend fun <B, T> post(caminho: String, sb: KSerializer<B>, corpo: B, s: KSerializer<T>): T {
        val c = creds()
        return executar(http, montar(c.baseUrl, caminho, c).post(corpo(sb, corpo)).build(), s)
    }

    private suspend fun <T> post(caminho: String, s: KSerializer<T>): T {
        val c = creds()
        return executar(http, montar(c.baseUrl, caminho, c).post("{}".toRequestBody(JSON)).build(), s)
    }

    suspend fun status(): Status = get("status", Status.serializer())
    suspend fun configuracao(): Configuracao = get("configuracao", Configuracao.serializer())

    // ---- Operador (venda no catálogo)
    suspend fun entrar(usuario: String, senha: String): SessaoResposta =
        post("sessao", Login.serializer(), Login(usuario, senha), SessaoResposta.serializer())

    suspend fun sair() {
        val c = creds()
        executar(http, montar(c.baseUrl, "sessao", c).delete().build(), Livre.serializer())
    }

    suspend fun caixa(): Caixa = get("caixa", Caixa.serializer())
    suspend fun abrirCaixa(valorAbertura: String): Caixa =
        post("caixa/abertura", Abertura.serializer(), Abertura(valorAbertura), Caixa.serializer())

    // ---- Ordens (cobrança do PDV web, pré-venda, estorno)
    suspend fun ordens(): Fila = get("ordens", Fila.serializer())
    suspend fun ordem(id: Long): Ordem = get("ordens/$id", Ordem.serializer())
    suspend fun processar(id: Long): Ordem = post("ordens/$id/processar", Ordem.serializer())
    suspend fun adicionarPagamento(id: Long, pagamento: Pagamento): Ordem =
        post("ordens/$id/pagamentos", Pagamento.serializer(), pagamento, Ordem.serializer())

    suspend fun concluir(id: Long, pedido: ConcluirPedido): ConcluirResposta =
        post("ordens/$id/concluir", ConcluirPedido.serializer(), pedido, ConcluirResposta.serializer())

    suspend fun rejeitar(id: Long, motivo: String): Ordem =
        post("ordens/$id/rejeitar", Motivo.serializer(), Motivo(motivo), Ordem.serializer())

    suspend fun liberar(id: Long): Ordem = post("ordens/$id/liberar", Ordem.serializer())
    suspend fun estorno(id: Long, aprovado: Boolean, motivo: String?): Ordem =
        post("ordens/$id/estorno", Estorno.serializer(), Estorno(aprovado, motivo), Ordem.serializer())

    // ---- Catálogo
    suspend fun secoes(): Pagina<Secao> = get("carga/secoes", Pagina.serializer(Secao.serializer()))
    suspend fun formasPagamento(): Pagina<FormaPagamento> = get("carga/formas_pagamento", Pagina.serializer(FormaPagamento.serializer()))
    suspend fun produtos(desde: String?, cursor: String?, limite: Int = 500): Pagina<Produto> =
        get("carga/produtos", Pagina.serializer(Produto.serializer()), mapOf("desde" to desde, "cursor" to cursor, "limite" to limite.toString()))

    suspend fun vender(venda: VendaPedido): VendaResposta = post("vendas", VendaPedido.serializer(), venda, VendaResposta.serializer())

    @kotlinx.serialization.Serializable
    private data class Login(val usuario: String, val senha: String)

    @kotlinx.serialization.Serializable
    private data class Abertura(@kotlinx.serialization.SerialName("valor_abertura") val valorAbertura: String)

    @kotlinx.serialization.Serializable
    private data class Motivo(val motivo: String)

    @kotlinx.serialization.Serializable
    private data class Estorno(val aprovado: Boolean, val motivo: String?)
}

