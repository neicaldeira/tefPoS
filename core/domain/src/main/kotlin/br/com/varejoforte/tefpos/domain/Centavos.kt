package br.com.varejoforte.tefpos.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Dinheiro no app é sempre em centavos (Long). Na API vai como texto com 2 casas ("10.00"). */
object Centavos {
    fun daApi(texto: String?): Long =
        if (texto.isNullOrBlank()) 0 else BigDecimal(texto.trim()).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()

    fun paraApi(centavos: Long): String = BigDecimal.valueOf(centavos, 2).toPlainString()

    /** "R$ 1.234,56" */
    fun formatar(centavos: Long): String {
        val sinal = if (centavos < 0) "-" else ""
        val abs = kotlin.math.abs(centavos)
        val reais = (abs / 100).toString().reversed().chunked(3).joinToString(".").reversed()
        return "${sinal}R$ $reais,${(abs % 100).toString().padStart(2, '0')}"
    }

    /** Valor digitado no teclado do POS (só dígitos, da direita: "1234" = R$ 12,34). */
    fun doTeclado(digitos: String): Long = digitos.filter { it.isDigit() }.take(11).ifEmpty { "0" }.toLong()
}

/** Quantidade em milésimos (3 casas, como no ERP), para os pesáveis. */
object Milesimos {
    fun paraApi(milesimos: Long): String = BigDecimal.valueOf(milesimos, 3).toPlainString()

    /** preço unitário (centavos) × quantidade (milésimos), arredondado como no ERP (meio para cima). */
    fun total(precoCentavos: Long, milesimos: Long): Long =
        BigDecimal.valueOf(precoCentavos).multiply(BigDecimal.valueOf(milesimos, 3)).setScale(0, RoundingMode.HALF_UP).longValueExact()
}
