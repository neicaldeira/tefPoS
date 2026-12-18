package br.com.varejoforte.tefpos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Barra do topo, como a do PDV: marca à esquerda e a loja/situação à direita. */
@Composable
fun Barra(titulo: String, subtitulo: String?, direita: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(Cores.destaque).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (subtitulo != null) Text(subtitulo, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
        }
        direita()
    }
}

/** Cartão branco com borda fina e cantos de 14 dp (QFrame#cartao do PDV Windows, .pdv-card do PDV online). */
@Composable
fun Cartao(modifier: Modifier = Modifier, titulo: String? = null, conteudo: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth()
            .background(Cores.cartao, RoundedCornerShape(14.dp))
            .border(1.dp, Cores.linha, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (titulo != null) {
            Text(titulo.uppercase(), color = Cores.sutil, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        conteudo()
    }
}

/** Pílula de situação (status_on / status_off / status_alerta do PDV Windows). */
@Composable
fun Pilula(texto: String, cor: Color) {
    Text(
        texto,
        color = cor,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.background(cor.copy(alpha = 0.12f), RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
fun BotaoPrincipal(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, cor: Color = Cores.destaque, habilitado: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = habilitado,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = cor),
    ) { Text(texto, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun BotaoSecundario(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)) {
        Text(texto, fontSize = 15.sp)
    }
}

@Composable
fun Aviso(texto: String, erro: Boolean) {
    val cor = if (erro) Cores.vermelho else Cores.verde
    Text(
        texto,
        color = cor,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().background(cor.copy(alpha = 0.10f), RoundedCornerShape(10.dp)).padding(12.dp),
    )
}
