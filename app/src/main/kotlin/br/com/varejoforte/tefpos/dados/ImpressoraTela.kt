package br.com.varejoforte.tefpos.dados

import br.com.varejoforte.tefpos.acquirer.Impressao
import br.com.varejoforte.tefpos.acquirer.PrinterGateway
import br.com.varejoforte.tefpos.domain.Cupom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** "Impressora" do simulador e reimpressão: mostra o cupom na tela, em 32 colunas como no papel. */
class ImpressoraTela : PrinterGateway {
    private val _cupom = MutableStateFlow<List<String>?>(null)
    val cupom: StateFlow<List<String>?> = _cupom

    override suspend fun imprimir(blocos: List<Impressao>) {
        _cupom.value = Cupom.comoTexto(blocos, colunas)
    }

    fun fechar() { _cupom.value = null }
}
