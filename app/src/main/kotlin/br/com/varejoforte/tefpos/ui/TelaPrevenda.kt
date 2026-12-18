package br.com.varejoforte.tefpos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.varejoforte.tefpos.Estado
import br.com.varejoforte.tefpos.acquirer.TipoPagamento
import br.com.varejoforte.tefpos.domain.Centavos

private fun nomeTipo(tipo: String?) = when (tipo) {
    "credito" -> "Crédito"
    "debito" -> "Débito"
    "pix" -> "PIX"
    "dinheiro" -> "Dinheiro"
    "voucher" -> "Vale"
    else -> tipo ?: "-"
}

private fun corTipo(tipo: String?) = when (tipo) {
    "dinheiro" -> Cores.dinheiro
    "pix" -> Cores.pix
    "voucher" -> Cores.voucher
    else -> Cores.cartaoPgto
}

/**
 * Pré-venda com vários pagamentos (delivery): total, pago e falta no topo, como o bloco do total do PDV; partes
 * pagas em lista; valor e as formas embaixo, com as cores da tela de fechamento do PDV Windows.
 */
@Composable
fun TelaPrevenda(
    estado: Estado,
    onPagar: (TipoPagamento?, Long, Int) -> Unit,
    onConcluir: () -> Unit,
    onSair: () -> Unit,
) {
    val pre = estado.prevenda ?: return
    val falta = estado.faltaPrevenda
    val livre = estado.ocupado == null
    var valor by rememberSaveable { mutableLongStateOf(falta) }
    var parcelas by rememberSaveable { mutableIntStateOf(1) }
    // Depois de cada parte, o valor sugerido volta a ser o que falta.
    LaunchedEffect(falta) { valor = falta; parcelas = 1 }

    Column(Modifier.fillMaxSize().background(Cores.fundo)) {
        Barra(
            "Pré-venda" + (pre.venda?.carrinho?.let { " · carrinho $it" } ?: ""),
            pre.venda?.cliente ?: pre.descricao,
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Bloco do total (cor do tema, como no PDV)
            Column(
                Modifier.fillMaxWidth().background(if (falta == 0L) Cores.verde else Cores.destaque, RoundedCornerShape(14.dp)).padding(16.dp),
            ) {
                Text(if (falta == 0L) "PAGO" else "FALTA", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(Centavos.formatar(falta), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Total ${Centavos.formatar(Centavos.daApi(pre.valor))} · pago ${Centavos.formatar(Centavos.daApi(pre.valor) - falta)}",
                    color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp,
                )
            }

            val partes = pre.pagamentos.map { it to false } + estado.partesPendentes.map { p ->
                br.com.varejoforte.tefpos.api.PagamentoOrdem(p.uuid, p.tipo, p.valor, p.parcelas, p.bandeira, p.nsu, p.autorizacao) to true
            }
            if (partes.isNotEmpty()) {
                Cartao(titulo = "Pagamentos") {
                    partes.forEach { (p, pendente) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pilula(nomeTipo(p.tipo), corTipo(p.tipo))
                            Text(
                                listOfNotNull(p.bandeira, if (p.parcelas > 1) "${p.parcelas}x" else null, if (pendente) "aguardando envio" else null).joinToString(" · "),
                                color = if (pendente) Cores.amarelo else Cores.sutil, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(start = 8.dp),
                            )
                            Text(Centavos.formatar(Centavos.daApi(p.valor)), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (falta > 0) {
                Cartao(titulo = "Próximo pagamento") {
                    CampoValor(valor, { valor = it })
                    if (valor > falta) {
                        Text("No dinheiro, troco de ${Centavos.formatar(valor - falta)}. Cartão e PIX vão até ${Centavos.formatar(falta)}.", color = Cores.amarelo, fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Parcelas no crédito", modifier = Modifier.weight(1f), color = Cores.sutil)
                        OutlinedButton(onClick = { if (parcelas > 1) parcelas-- }, enabled = livre) { Text("−") }
                        Text("${parcelas}x", modifier = Modifier.width(48.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                        OutlinedButton(onClick = { if (parcelas < 12) parcelas++ }, enabled = livre) { Text("+") }
                    }
                    val cartaoOk = livre && valor in 1..falta
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotaoPrincipal("Crédito", { onPagar(TipoPagamento.CREDITO, valor, parcelas) }, Modifier.weight(1f), Cores.cartaoPgto, cartaoOk)
                        BotaoPrincipal("Débito", { onPagar(TipoPagamento.DEBITO, valor, 1) }, Modifier.weight(1f), Cores.cartaoPgto, cartaoOk)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BotaoPrincipal("PIX", { onPagar(TipoPagamento.PIX, valor, 1) }, Modifier.weight(1f), Cores.pix, cartaoOk)
                        BotaoPrincipal("Dinheiro", { onPagar(null, valor, 1) }, Modifier.weight(1f), Cores.dinheiro, livre && valor > 0)
                    }
                }
            }

            AvisoEOcupado(estado)

            BotaoPrincipal("Fechar venda", onConcluir, cor = Cores.verde, habilitado = livre && falta == 0L && partes.isNotEmpty())
            BotaoSecundario(if (partes.isEmpty()) "Voltar" else "Deixar para depois", onSair)
            if (partes.isNotEmpty() && falta > 0) {
                Text("Ao sair, a pré-venda volta para a fila com o que já foi pago.", color = Cores.sutil, fontSize = 12.sp)
            }
        }
    }
}

/** Valor digitado como no teclado do POS: os dígitos entram pela direita (1, 12, 1,23...). */
@Composable
fun CampoValor(centavos: Long, onMudar: (Long) -> Unit) {
    val texto = Centavos.formatar(centavos)
    OutlinedTextField(
        value = TextFieldValue(texto, TextRange(texto.length)),
        onValueChange = { onMudar(Centavos.doTeclado(it.text)) },
        label = { Text("Valor") },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}
