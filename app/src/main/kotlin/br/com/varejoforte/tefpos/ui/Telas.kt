package br.com.varejoforte.tefpos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.varejoforte.tefpos.BuildConfig
import br.com.varejoforte.tefpos.Estado
import br.com.varejoforte.tefpos.api.Ordem
import br.com.varejoforte.tefpos.domain.Centavos

@Composable
fun AvisoEOcupado(estado: Estado) {
    estado.aviso?.let { Aviso(it, estado.avisoErro) }
    estado.ocupado?.let {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.padding(4.dp), strokeWidth = 3.dp)
            Text(it, color = Cores.sutil)
        }
    }
}

// ---------------------------------------------------------------------------------------------- Ativação

@Composable
fun TelaAtivacao(estado: Estado, onLerQr: () -> Unit, onAtivar: (String, String) -> Unit) {
    var api by rememberSaveable { mutableStateOf(estado.apiSugerida) }
    var chave by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Cores.fundo)) {
        Barra("VF Smart", "Ativação da maquininha")
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Cartao(titulo = "Como ativar") {
                Text("No ERP, abra Integrações → VF Smart, cadastre a maquininha e toque em Chave. Leia o QR Code com a câmera ou digite a chave.")
                Text("Credenciadora: ${BuildConfig.CREDENCIADORA} · app ${BuildConfig.VERSION_NAME}", color = Cores.sutil, fontSize = 13.sp)
                Text("Nº de série: ${estado.numeroSerie}", color = Cores.sutil, fontSize = 13.sp)
            }
            BotaoPrincipal("Ler QR Code", onLerQr, habilitado = estado.ocupado == null)
            Cartao(titulo = "Ou digite") {
                OutlinedTextField(
                    value = chave, onValueChange = { chave = it.uppercase() }, label = { Text("Chave (POS-XXXX-XXXX-XXXX)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                )
                OutlinedTextField(
                    value = api, onValueChange = { api = it.trim() }, label = { Text("Servidor") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                BotaoPrincipal("Ativar", { onAtivar(api, chave) }, habilitado = estado.ocupado == null && chave.isNotBlank())
            }
            AvisoEOcupado(estado)
            Text(
                "VF Smart · ${BuildConfig.DESENVOLVEDOR} · CNPJ 42.282.859/0001-89",
                color = Cores.sutil, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------- Início (fila)

@Composable
fun TelaInicio(
    estado: Estado,
    onCobrar: (Ordem) -> Unit,
    onEstornar: (Ordem) -> Unit,
    onLiberar: (Ordem) -> Unit,
    onAbrirPrevenda: (Ordem) -> Unit,
    onAtualizar: () -> Unit,
    onEntrar: () -> Unit,
    onSair: () -> Unit,
    onDescartarRecusados: () -> Unit,
) {
    val c = estado.configuracao
    var busca by rememberSaveable { mutableStateOf("") }
    // Lupa: filtra as pré-vendas pelo carrinho, cliente ou número (cobranças e estornos aparecem sempre).
    val termo = busca.trim().lowercase()
    val visiveis = if (termo.isEmpty()) estado.ordens else estado.ordens.filter { o ->
        o.tipo != "prevenda" || listOfNotNull(o.venda?.carrinho?.toString(), o.venda?.cliente, o.identificador, o.descricao).any { it.lowercase().contains(termo) }
    }
    Column(Modifier.fillMaxSize().background(Cores.fundo)) {
        Barra("VF Smart", listOfNotNull(c?.loja?.nome, c?.terminal?.nome).joinToString(" · ").ifEmpty { null }) {
            when (estado.online) {
                true -> Pilula("on-line", Color.White)
                false -> Pilula("sem conexão", Color(0xFFFFE0B2))
                null -> {}
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { AvisoEOcupado(estado) }
            if (estado.pendentes > 0) {
                item {
                    Cartao(titulo = "Aguardando envio ao ERP") {
                        Text("${estado.pendentes} aviso(s) guardado(s) na maquininha. Vão sozinhos quando a conexão voltar.")
                        if (estado.recusados > 0) {
                            Text("${estado.recusados} foi(ram) recusado(s) pelo ERP. Confira no ERP e descarte.", color = Cores.vermelho)
                            BotaoSecundario("Descartar recusados", onDescartarRecusados)
                        }
                        BotaoSecundario("Tentar agora", onAtualizar)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("COBRANÇAS E PRÉ-VENDAS", color = Cores.sutil, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onAtualizar) { Text("Atualizar") }
                }
            }
            if (estado.ordens.count { it.tipo == "prevenda" } > 3) {
                item {
                    OutlinedTextField(
                        busca, { busca = it }, label = { Text("Buscar pré-venda (carrinho ou cliente)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (estado.ordens.isEmpty()) {
                item {
                    Cartao {
                        Text("Nada na fila.", fontWeight = FontWeight.SemiBold)
                        Text("Cobranças do PDV, pré-vendas e estornos aparecem aqui sozinhos.", color = Cores.sutil, fontSize = 13.sp)
                    }
                }
            }
            items(visiveis, key = { it.id }) { o -> CartaoOrdem(o, estado.ocupado == null, onCobrar, onEstornar, onLiberar, onAbrirPrevenda) }
            item {
                Cartao(titulo = "Venda no POS") {
                    if (c?.recursos?.catalogo != true) {
                        Text("A venda pelo catálogo está desligada nesta loja (Integrações → VF Smart).", color = Cores.sutil, fontSize = 13.sp)
                    } else if (estado.operador == null) {
                        Text("Entre com o usuário do PDV online. As vendas vão para o seu turno no caixa 0.", fontSize = 14.sp)
                        BotaoPrincipal("Entrar", onEntrar, habilitado = estado.ocupado == null)
                    } else {
                        Text("Operador: ${estado.operador.nome}", fontWeight = FontWeight.SemiBold)
                        Text("Catálogo e carrinho chegam na etapa 5.", color = Cores.sutil, fontSize = 13.sp)
                        BotaoSecundario("Sair", onSair)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun CartaoOrdem(o: Ordem, livre: Boolean, onCobrar: (Ordem) -> Unit, onEstornar: (Ordem) -> Unit, onLiberar: (Ordem) -> Unit, onAbrirPrevenda: (Ordem) -> Unit) {
    val (rotulo, cor) = when (o.tipo) {
        "estorno" -> "ESTORNO" to Cores.vermelho
        "prevenda" -> "PRÉ-VENDA" to Cores.pix
        else -> "COBRANÇA" to Cores.destaque
    }
    Cartao {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pilula(rotulo, cor)
            Spacer(Modifier.weight(1f))
            Text(Centavos.formatar(Centavos.daApi(if (o.tipo == "estorno") o.valor else o.falta)), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        val titulo = listOfNotNull(o.venda?.carrinho?.let { "Carrinho $it" }, o.venda?.cliente).joinToString(" · ")
        if (titulo.isNotEmpty()) Text(titulo, fontWeight = FontWeight.SemiBold)
        o.descricao?.let { Text(it, color = Cores.sutil, fontSize = 13.sp) }
        if (o.tipo == "prevenda" && Centavos.daApi(o.pago) > 0) {
            Text("Pago ${Centavos.formatar(Centavos.daApi(o.pago))} de ${Centavos.formatar(Centavos.daApi(o.valor))}", color = Cores.verde, fontSize = 13.sp)
        }
        if (o.tipo == "cobranca") {
            Text("${o.forma ?: "cartão"}${if (o.parcelas > 1) " em ${o.parcelas}x" else ""}", color = Cores.sutil, fontSize = 13.sp)
        }
        when (o.tipo) {
            "estorno" -> BotaoPrincipal("Estornar", { onEstornar(o) }, cor = Cores.vermelho, habilitado = livre)
            "prevenda" -> BotaoPrincipal(if (o.travadaPorMim) "Continuar" else "Receber", { onAbrirPrevenda(o) }, cor = Cores.pix, habilitado = livre)
            else -> {
                BotaoPrincipal("Cobrar", { onCobrar(o) }, habilitado = livre)
                if (o.travadaPorMim) BotaoSecundario("Desistir", { onLiberar(o) })
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- Login do operador

@Composable
fun TelaLogin(estado: Estado, onEntrar: (String, String) -> Unit, onVoltar: () -> Unit) {
    var usuario by rememberSaveable { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Cores.fundo)) {
        Barra("Entrar", estado.configuracao?.loja?.nome)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Cartao(titulo = "Usuário do PDV online") {
                OutlinedTextField(usuario, { usuario = it }, label = { Text("E-mail ou login") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(senha, { senha = it }, label = { Text("Senha") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                BotaoPrincipal("Entrar", { onEntrar(usuario, senha) }, habilitado = estado.ocupado == null)
                BotaoSecundario("Voltar", onVoltar)
            }
            AvisoEOcupado(estado)
        }
    }
}

// ---------------------------------------------------------------------------------------------- Cupom (simulador)

@Composable
fun DialogoCupom(linhas: List<String>, onFechar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFechar,
        confirmButton = { TextButton(onClick = onFechar) { Text("Fechar") } },
        title = { Text("Impressão") },
        text = {
            Box(Modifier.background(Color(0xFFFFFDF6)).padding(8.dp)) {
                Text(linhas.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 13.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()))
            }
        },
    )
}
