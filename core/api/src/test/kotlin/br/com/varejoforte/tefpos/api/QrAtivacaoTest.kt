package br.com.varejoforte.tefpos.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QrAtivacaoTest {
    @Test fun `le o QR gerado no ERP`() {
        val qr = QrAtivacao.ler("tefpos://ativar?api=https%3A%2F%2Ferp.varejoforte.com.br%2Fapi%2Fpos%2Fv1&chave=POS-ABCD-EFGH-JKLM")
        assertEquals(QrAtivacao("https://erp.varejoforte.com.br/api/pos/v1", "POS-ABCD-EFGH-JKLM"), qr)
    }

    @Test fun `aceita a chave digitada de qualquer jeito`() {
        assertEquals("POS-ABCD-EFGH-JKLM", QrAtivacao.ler(" pos abcd efgh jklm ")?.chave)
        assertEquals("POS-ABCD-EFGH-JKLM", QrAtivacao.ler("abcdefghjklm")?.chave)
        assertNull(QrAtivacao.ler("POS-ABCD-EFGH-JKL0")) // 0 não existe na chave
        assertNull(QrAtivacao.ler("tefpos://ativar?api=javascript:x&chave=lixo"))
    }
}
