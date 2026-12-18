package br.com.varejoforte.tefpos.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/**
 * Cores do PDV Windows (pdvOff, src/pdv/ui/tema: paleta "azul") e do PDV online (v2, resources/css/app.scss):
 * azul da marca #0099CC, marinho #08233A, fundo cinza claro e cartões brancos com borda fina e cantos de 14 px.
 */
object Cores {
    val destaque = Color(0xFF0099CC)
    val destaqueEscuro = Color(0xFF00759C)
    val destaqueSuave = Color(0xFFE5F5FB)
    val marinho = Color(0xFF08233A)
    val fundo = Color(0xFFF3F5F7)
    val cartao = Color(0xFFFFFFFF)
    val linha = Color(0xFFE2E7EC)
    val texto = Color(0xFF1C2430)
    val sutil = Color(0xFF6B7685)
    val vermelho = Color(0xFFD93025)
    val amarelo = Color(0xFFD97706)
    val verde = Color(0xFF1E8E5A)

    // Formas de pagamento: as mesmas cores da tela de fechamento do PDV Windows.
    val dinheiro = Color(0xFF1E8E5A)
    val cartaoPgto = Color(0xFF0099CC)
    val pix = Color(0xFFE8710A)
    val voucher = Color(0xFF7E57C2)
}

@Composable
fun TemaTefPos(conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Cores.destaque,
            onPrimary = Color.White,
            primaryContainer = Cores.destaqueSuave,
            onPrimaryContainer = Cores.destaqueEscuro,
            secondary = Cores.marinho,
            background = Cores.fundo,
            onBackground = Cores.texto,
            surface = Cores.cartao,
            onSurface = Cores.texto,
            onSurfaceVariant = Cores.sutil,
            outline = Cores.linha,
            error = Cores.vermelho,
        ),
        shapes = Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(16.dp)),
        content = conteudo,
    )
}
