package br.com.varejoforte.tefpos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.varejoforte.tefpos.ui.DialogoCupom
import br.com.varejoforte.tefpos.ui.TelaAtivacao
import br.com.varejoforte.tefpos.ui.TelaInicio
import br.com.varejoforte.tefpos.ui.TelaLogin
import br.com.varejoforte.tefpos.ui.TelaPrevenda
import br.com.varejoforte.tefpos.ui.TemaTefPos
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class MainActivity : ComponentActivity() {
    private val vm: PrincipalViewModel by viewModels()

    private val leitor = registerForActivityResult(ScanContract()) { r ->
        r.contents?.let { vm.qrLido(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TemaTefPos {
                val estado by vm.estado.collectAsStateWithLifecycle()
                val cupom by vm.cupom.collectAsStateWithLifecycle()
                when (estado.tela) {
                    Tela.ATIVACAO -> TelaAtivacao(estado, onLerQr = ::lerQr, onAtivar = vm::ativar)
                    Tela.INICIO -> TelaInicio(
                        estado,
                        onCobrar = { vm.cobrar(it) },
                        onEstornar = vm::estornar,
                        onLiberar = { vm.liberar(it) },
                        onAbrirPrevenda = vm::abrirPrevenda,
                        onAtualizar = { vm.atualizarAgora() },
                        onEntrar = vm::abrirLogin,
                        onSair = { vm.sair() },
                        onDescartarRecusados = { vm.descartarRecusados() },
                    )
                    Tela.PREVENDA -> {
                        BackHandler { vm.sairPrevenda() }
                        TelaPrevenda(estado, onPagar = vm::pagarParte, onConcluir = vm::concluirPrevenda, onSair = vm::sairPrevenda)
                    }
                    Tela.LOGIN -> {
                        BackHandler { vm.voltarInicio() }
                        TelaLogin(estado, onEntrar = vm::entrar, onVoltar = vm::voltarInicio)
                    }
                }
                cupom?.let { DialogoCupom(it, vm::fecharCupom) }
            }
        }
    }

    private fun lerQr() {
        leitor.launch(
            ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Aponte para o QR Code em Integrações → VF Smart")
                .setBeepEnabled(false).setOrientationLocked(true),
        )
    }
}
