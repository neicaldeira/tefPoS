package br.com.varejoforte.tefpos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.com.varejoforte.tefpos.acquirer.Alinhamento
import br.com.varejoforte.tefpos.acquirer.Impressao
import br.com.varejoforte.tefpos.acquirer.PedidoEstorno
import br.com.varejoforte.tefpos.acquirer.ResultadoPagamento
import br.com.varejoforte.tefpos.acquirer.TipoPagamento
import br.com.varejoforte.tefpos.api.ApiException
import br.com.varejoforte.tefpos.api.AtivacaoPedido
import br.com.varejoforte.tefpos.api.ConcluirResposta
import br.com.varejoforte.tefpos.api.Configuracao
import br.com.varejoforte.tefpos.api.Credenciais
import br.com.varejoforte.tefpos.api.Operador
import br.com.varejoforte.tefpos.api.Ordem
import br.com.varejoforte.tefpos.api.Pagamento
import br.com.varejoforte.tefpos.api.PosApi
import br.com.varejoforte.tefpos.api.QrAtivacao
import br.com.varejoforte.tefpos.dados.NumeroSerie
import br.com.varejoforte.tefpos.domain.Centavos
import br.com.varejoforte.tefpos.domain.Cupom
import br.com.varejoforte.tefpos.domain.Entrega
import br.com.varejoforte.tefpos.domain.Estorno
import br.com.varejoforte.tefpos.domain.Pagamentos
import br.com.varejoforte.tefpos.domain.ResultadoCobranca
import br.com.varejoforte.tefpos.domain.TipoEnvio
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Tela { ATIVACAO, INICIO, LOGIN, PREVENDA }

data class Estado(
    val tela: Tela,
    val configuracao: Configuracao? = null,
    val operador: Operador? = null,
    val ordens: List<Ordem> = emptyList(),
    val online: Boolean? = null,
    val pendentes: Int = 0,
    val recusados: Int = 0,
    val ocupado: String? = null,
    val aviso: String? = null,
    val avisoErro: Boolean = false,
    val apiSugerida: String = BuildConfig.API_PADRAO,
    val numeroSerie: String = "",
    /** Pré-venda aberta (travada nesta maquininha). */
    val prevenda: Ordem? = null,
    /** Partes já pagas na credenciadora que ainda não chegaram ao ERP (sem internet). */
    val partesPendentes: List<Pagamento> = emptyList(),
) {
    val faltaPrevenda: Long
        get() = prevenda?.let { (Centavos.daApi(it.falta) - partesPendentes.sumOf { p -> Centavos.daApi(p.valor) }).coerceAtLeast(0) } ?: 0
}

class PrincipalViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TefPosApp
    private val prefs = app.preferencias

    private val _estado = MutableStateFlow(
        Estado(
            tela = if (prefs.credenciais == null) Tela.ATIVACAO else Tela.INICIO,
            configuracao = prefs.configuracao,
            operador = prefs.operador,
            apiSugerida = prefs.ultimaApi ?: BuildConfig.API_PADRAO,
            numeroSerie = NumeroSerie.obter(application),
        ),
    )
    val estado: StateFlow<Estado> = _estado
    val cupom = app.tela.cupom

    private var consulta: Job? = null

    init {
        if (_estado.value.tela == Tela.INICIO) iniciarConsulta()
    }

    fun fecharAviso() = _estado.update { it.copy(aviso = null) }
    fun fecharCupom() = app.tela.fechar()

    private fun avisar(texto: String, erro: Boolean = false) = _estado.update { it.copy(aviso = texto, avisoErro = erro, ocupado = null) }

    // ------------------------------------------------------------------ Ativação

    fun ativar(apiDigitada: String, chaveDigitada: String) {
        val qr = QrAtivacao.ler(chaveDigitada)
        val api = (qr?.api ?: apiDigitada).trim().trimEnd('/')
        val chave = qr?.chave ?: QrAtivacao.normalizarChave(chaveDigitada)
        if (!QrAtivacao.chaveValida(chave)) return avisar("Chave inválida. Ela tem o formato POS-XXXX-XXXX-XXXX.", true)
        if (!api.startsWith("https://") && !api.startsWith("http://")) return avisar("Informe o endereço do servidor (https://...).", true)
        val serie = _estado.value.numeroSerie
        _estado.update { it.copy(ocupado = "Ativando a maquininha...", aviso = null) }
        viewModelScope.launch {
            try {
                val r = PosApi.ativar(api, AtivacaoPedido(chave, serie, Credenciadora.modelo, BuildConfig.CREDENCIADORA, BuildConfig.VERSION_NAME))
                prefs.ultimaApi = api
                prefs.salvarAtivacao(Credenciais(api, r.token, serie), r.configuracao)
                prefs.operador = null
                _estado.update { it.copy(tela = Tela.INICIO, configuracao = r.configuracao, operador = null, ocupado = null, aviso = "Maquininha ${r.terminal.nome} ativada na loja ${r.configuracao.loja.nome}.", avisoErro = false) }
                iniciarConsulta()
            } catch (e: ApiException) {
                avisar(e.message, true)
            }
        }
    }

    /** Leitura do QR: preenche e já ativa. */
    fun qrLido(texto: String) {
        val qr = QrAtivacao.ler(texto) ?: return avisar("Este QR Code não é de ativação do VF Smart.", true)
        ativar(qr.api ?: _estado.value.apiSugerida, qr.chave)
    }

    private fun desativado(e: ApiException) {
        consulta?.cancel()
        prefs.desativar()
        _estado.update { it.copy(tela = Tela.ATIVACAO, configuracao = null, operador = null, ordens = emptyList(), aviso = "${e.message} Ative a maquininha de novo.", avisoErro = true, ocupado = null) }
    }

    // ------------------------------------------------------------------ Fila (push vem depois; por enquanto consulta)

    private fun iniciarConsulta() {
        consulta?.cancel()
        consulta = viewModelScope.launch {
            launch { app.banco.outbox().contar().collect { n -> _estado.update { it.copy(pendentes = n) } } }
            runCatching { prefs.configuracao = app.api.configuracao().also { c -> _estado.update { it.copy(configuracao = c) } } }
            while (isActive) {
                atualizar()
                delay((_estado.value.configuracao?.consultaSegundos ?: 30).coerceIn(5, 300) * 1000L)
            }
        }
    }

    fun atualizarAgora() = viewModelScope.launch { atualizar() }

    private suspend fun atualizar() {
        try {
            val entregas = app.outbox.reenviar()
            entregas.filterIsInstance<Entrega.Enviado>().forEach { tratarResposta(it) }
            atualizarPrevenda()
            val fila = app.api.ordens()
            val recusados = app.outbox.pendentes().count { it.recusado }
            _estado.update { it.copy(ordens = fila.ordens, online = true, recusados = recusados) }
        } catch (e: ApiException) {
            if (e.precisaAtivar) return desativado(e)
            _estado.update { it.copy(online = !e.semConexao && it.online != false) }
            if (!e.semConexao) avisar(e.message, true)
        }
    }

    /** Pré-venda aberta: partes que estavam guardadas e já chegaram ao ERP saem da lista local. */
    private suspend fun atualizarPrevenda() {
        val pre = _estado.value.prevenda ?: return
        val atual = app.api.ordem(pre.id)
        val noErp = atual.pagamentos.mapNotNull { it.uuid }.toSet()
        _estado.update { e -> e.copy(prevenda = atual, partesPendentes = e.partesPendentes.filterNot { it.uuid in noErp }) }
    }

    /** Resposta que chegou pela outbox: imprime o cupom da pré-venda fechada. */
    private suspend fun tratarResposta(entrega: Entrega.Enviado) {
        val r = entrega.resposta as? ConcluirResposta ?: return
        if (r.impressao.isNotEmpty()) app.impressora.imprimir(Cupom.daApi(r.impressao))
    }

    // ------------------------------------------------------------------ Cobrança e estorno (etapa 3)

    fun cobrar(ordem: Ordem, tipo: TipoPagamento? = null) {
        _estado.update { it.copy(ocupado = "Cobrando ${Centavos.formatar(Centavos.daApi(ordem.falta))} na credenciadora...", aviso = null) }
        viewModelScope.launch {
            val r = app.cobranca.cobrar(ordem, tipo ?: Pagamentos.tipo(ordem.forma) ?: TipoPagamento.CREDITO)
            when (r) {
                is ResultadoCobranca.Pago -> {
                    imprimirComprovante(r.pagamento)
                    avisar(
                        when (r.entrega) {
                            is Entrega.Enviado -> "Pagamento aprovado e enviado ao ERP."
                            is Entrega.Pendente -> "Pagamento aprovado. Sem internet agora: o aviso ao ERP vai sozinho quando a conexão voltar."
                            is Entrega.Recusado -> "Pagamento aprovado, mas o ERP recusou: ${(r.entrega as Entrega.Recusado).erro.message}"
                        },
                        r.entrega is Entrega.Recusado,
                    )
                }
                is ResultadoCobranca.NaoPago -> avisar(r.motivo, true)
                is ResultadoCobranca.Erro -> avisar(r.mensagem, true)
            }
            atualizar()
        }
    }

    fun estornar(ordem: Ordem) {
        val pago = ordem.pagamentos.firstOrNull()
        _estado.update { it.copy(ocupado = "Estornando na credenciadora...", aviso = null) }
        viewModelScope.launch {
            val r = app.credenciadora.estornar(
                PedidoEstorno(
                    id = "estorno-${ordem.id}", centavos = Centavos.daApi(pago?.valor ?: ordem.valor), nsu = pago?.nsu,
                    autorizacao = pago?.autorizacao, tipo = Pagamentos.tipo(pago?.tipo) ?: TipoPagamento.CREDITO,
                ),
            )
            val aprovado = r is ResultadoPagamento.Aprovado
            val motivo = when (r) {
                is ResultadoPagamento.Negado -> r.motivo
                is ResultadoPagamento.Cancelado -> r.motivo
                is ResultadoPagamento.Indefinido -> r.motivo
                is ResultadoPagamento.Aprovado -> null
            }
            if (r is ResultadoPagamento.Indefinido || r is ResultadoPagamento.Cancelado) {
                // Não sabe ou desistiu: não avisa o ERP, a ordem continua na fila para tentar de novo.
                avisar(motivo ?: "Estorno não feito.", true)
                return@launch
            }
            if (r is ResultadoPagamento.Aprovado) imprimirComprovante(r)
            app.outbox.enviar("estorno-${ordem.id}-${System.currentTimeMillis()}", TipoEnvio.ESTORNO, ordem.id,
                PosApi.json.encodeToString(Estorno.serializer(), Estorno(aprovado, motivo)))
            avisar(if (aprovado) "Estorno feito e enviado ao ERP." else "Estorno recusado: $motivo", !aprovado)
            atualizar()
        }
    }

    fun liberar(ordem: Ordem) = viewModelScope.launch {
        try {
            app.api.liberar(ordem.id)
        } catch (e: ApiException) {
            avisar(e.message, true)
        }
        atualizar()
    }

    private suspend fun imprimirComprovante(p: ResultadoPagamento.Aprovado) {
        if (p.comprovante.isEmpty()) return
        app.impressora.imprimir(p.comprovante.map { Impressao.Texto(it, Alinhamento.CENTRO) } + Impressao.Avancar(3))
    }

    fun descartarRecusados() = viewModelScope.launch {
        app.outbox.pendentes().filter { it.recusado }.forEach { app.outbox.descartar(it.id) }
        _estado.update { it.copy(recusados = 0) }
    }

    // ------------------------------------------------------------------ Pré-venda em partes (etapa 4)

    fun abrirPrevenda(ordem: Ordem) {
        _estado.update { it.copy(ocupado = "Abrindo a pré-venda...", aviso = null) }
        viewModelScope.launch {
            try {
                val travada = app.cobranca.travar(ordem)
                _estado.update { it.copy(tela = Tela.PREVENDA, prevenda = travada, partesPendentes = emptyList(), ocupado = null) }
            } catch (e: ApiException) {
                if (e.precisaAtivar) return@launch desativado(e)
                avisar(e.message, true)
                atualizar()
            }
        }
    }

    /** Uma parte: cartão e PIX vão à credenciadora; dinheiro entra direto (o que passar do que falta é troco). */
    fun pagarParte(tipo: TipoPagamento?, centavos: Long, parcelas: Int) {
        val e = _estado.value
        val pre = e.prevenda ?: return
        val falta = e.faltaPrevenda
        if (centavos <= 0) return avisar("Informe o valor.", true)
        if (tipo != null && centavos > falta) return avisar("No cartão e no PIX o valor vai até ${Centavos.formatar(falta)}.", true)
        val ordem = pre.copy(falta = Centavos.paraApi(falta))
        _estado.update { it.copy(ocupado = if (tipo == null) "Lançando dinheiro..." else "Cobrando ${Centavos.formatar(centavos)} na credenciadora...", aviso = null) }
        viewModelScope.launch {
            if (tipo == null) {
                val entrega = app.cobranca.parteEmDinheiro(ordem, centavos)
                val troco = (centavos - falta).coerceAtLeast(0)
                registrarParte(entrega, if (troco > 0) "Troco: ${Centavos.formatar(troco)}." else "Dinheiro lançado.")
                return@launch
            }
            when (val r = app.cobranca.pagarParte(ordem, tipo, centavos, parcelas)) {
                is ResultadoCobranca.Pago -> {
                    imprimirComprovante(r.pagamento)
                    registrarParte(r.entrega, "Pagamento aprovado.")
                }
                is ResultadoCobranca.NaoPago -> avisar(r.motivo, true)
                is ResultadoCobranca.Erro -> avisar(r.mensagem, true)
            }
        }
    }

    private fun registrarParte(entrega: Entrega, ok: String) {
        when (entrega) {
            is Entrega.Enviado -> {
                val ordem = entrega.resposta as? Ordem
                _estado.update { it.copy(prevenda = ordem ?: it.prevenda, ocupado = null, aviso = ok, avisoErro = false) }
            }
            is Entrega.Pendente -> {
                val p = PosApi.json.decodeFromString(Pagamento.serializer(), entrega.envio.corpo)
                _estado.update { it.copy(partesPendentes = it.partesPendentes + p, ocupado = null, aviso = "$ok Sem internet: a parte vai ao ERP quando a conexão voltar.", avisoErro = false) }
            }
            is Entrega.Recusado -> avisar("O ERP recusou a parte: ${entrega.erro.message}", true)
        }
    }

    /** Fecha a pré-venda: o ERP finaliza a venda, emite a NFC-e quando a loja emite, e o cupom sai na hora. */
    fun concluirPrevenda() {
        val e = _estado.value
        val pre = e.prevenda ?: return
        if (e.faltaPrevenda > 0) return avisar("Ainda falta ${Centavos.formatar(e.faltaPrevenda)}.", true)
        _estado.update { it.copy(ocupado = "Fechando a venda no ERP...", aviso = null) }
        viewModelScope.launch {
            when (val entrega = app.cobranca.concluirPrevenda(pre)) {
                is Entrega.Enviado -> {
                    val r = entrega.resposta as ConcluirResposta
                    if (r.impressao.isNotEmpty()) app.impressora.imprimir(Cupom.daApi(r.impressao))
                    val nfce = r.venda?.nfce
                    val texto = when {
                        nfce?.status == "authorized" -> "Venda fechada. NFC-e ${nfce.numero ?: ""} autorizada."
                        nfce != null -> "Venda fechada. NFC-e: ${nfce.mensagem ?: nfce.status}."
                        else -> "Venda fechada."
                    }
                    _estado.update { it.copy(tela = Tela.INICIO, prevenda = null, partesPendentes = emptyList(), ocupado = null, aviso = texto, avisoErro = false) }
                }
                is Entrega.Pendente -> _estado.update {
                    it.copy(tela = Tela.INICIO, prevenda = null, partesPendentes = emptyList(), ocupado = null, avisoErro = false,
                        aviso = "Pago. Sem internet agora: a venda fecha no ERP e o cupom sai quando a conexão voltar.")
                }
                is Entrega.Recusado -> avisar("O ERP não fechou a venda: ${entrega.erro.message}", true)
            }
            atualizar()
        }
    }

    /** Sai da pré-venda sem fechar: ela volta para a fila com as partes já pagas (outra maquininha pode terminar). */
    fun sairPrevenda() {
        val pre = _estado.value.prevenda
        _estado.update { it.copy(tela = Tela.INICIO, prevenda = null, partesPendentes = emptyList(), aviso = null) }
        if (pre != null && _estado.value.pendentes == 0) liberar(pre) else atualizarAgora()
    }

    // ------------------------------------------------------------------ Operador (venda no catálogo, etapa 5)

    fun abrirLogin() = _estado.update { it.copy(tela = Tela.LOGIN, aviso = null) }
    fun voltarInicio() = _estado.update { it.copy(tela = Tela.INICIO, aviso = null) }

    fun entrar(usuario: String, senha: String) {
        if (usuario.isBlank() || senha.isBlank()) return avisar("Informe usuário e senha.", true)
        _estado.update { it.copy(ocupado = "Entrando...", aviso = null) }
        viewModelScope.launch {
            try {
                val r = app.api.entrar(usuario.trim(), senha)
                prefs.operador = r.operador
                val caixa = r.caixa?.takeIf { it.aberto }?.let { " Turno aberto no caixa 0." } ?: " O turno no caixa 0 ainda não está aberto."
                _estado.update { it.copy(tela = Tela.INICIO, operador = r.operador, ocupado = null, aviso = "Olá, ${r.operador.nome}.$caixa", avisoErro = false) }
            } catch (e: ApiException) {
                if (e.precisaAtivar) return@launch desativado(e)
                avisar(e.message, true)
            }
        }
    }

    fun sair() = viewModelScope.launch {
        runCatching { app.api.sair() }
        prefs.operador = null
        _estado.update { it.copy(operador = null, aviso = "Operador saiu.", avisoErro = false) }
    }
}
