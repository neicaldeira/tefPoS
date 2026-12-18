package br.com.varejoforte.tefpos.domain

import br.com.varejoforte.tefpos.acquirer.Alinhamento
import br.com.varejoforte.tefpos.acquirer.Impressao
import br.com.varejoforte.tefpos.api.BlocoImpressao

/** Converte o cupom do ERP (`impressao`) para a impressora, e para texto (simulador e reimpressão na tela). */
object Cupom {
    fun daApi(blocos: List<BlocoImpressao>): List<Impressao> = blocos.mapNotNull { b ->
        when (b.tipo) {
            "texto" -> Impressao.Texto(b.conteudo.orEmpty(), when (b.alinhamento) {
                "centro" -> Alinhamento.CENTRO
                "direita" -> Alinhamento.DIREITA
                else -> Alinhamento.ESQUERDA
            }, b.negrito)
            "qrcode" -> b.conteudo?.let { Impressao.QrCode(it) }
            "linha" -> Impressao.Linha
            "avancar" -> Impressao.Avancar(b.linhas ?: 1)
            else -> null // bloco novo que esta versão não conhece: pula
        }
    }

    fun comoTexto(blocos: List<Impressao>, colunas: Int = 32): List<String> = blocos.flatMap { b ->
        when (b) {
            is Impressao.Texto -> b.conteudo.split('\n').map { linha ->
                when (b.alinhamento) {
                    Alinhamento.ESQUERDA -> linha
                    Alinhamento.CENTRO -> linha.padStart((colunas + linha.length) / 2)
                    Alinhamento.DIREITA -> linha.padStart(colunas)
                }
            }
            is Impressao.QrCode -> listOf("[QR Code]".padStart((colunas + 9) / 2))
            Impressao.Linha -> listOf("-".repeat(colunas))
            is Impressao.Avancar -> List(b.linhas) { "" }
        }
    }
}
