package com.example.farmmate.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * All money is integer paisa (1 NPR = 100 paisa); all quantities are integer millilitres.
 * No floating point is used for financial arithmetic.
 */
object MoneyCalculator {

    /** total_paisa = quantityMl * pricePaisaPerLitre / 1000, rounded HALF_UP. */
    fun deliveryTotalPaisa(quantityMl: Int, pricePaisaPerLitre: Int): Long {
        require(quantityMl >= 0) { "quantity must not be negative" }
        require(pricePaisaPerLitre >= 0) { "price must not be negative" }
        return BigDecimal(quantityMl.toLong() * pricePaisaPerLitre.toLong())
            .divide(BigDecimal(1000), 0, RoundingMode.HALF_UP)
            .toLong()
    }

    /** Outstanding = sales - payments. Negative means the customer has paid in advance. */
    fun balancePaisa(totalSalesPaisa: Long, totalPaymentsPaisa: Long): Long =
        totalSalesPaisa - totalPaymentsPaisa

    /** Parses user input such as "2", "2.5", "0.75" into millilitres. Returns null if invalid. */
    fun parseLitresToMl(text: String): Int? {
        val d = text.trim().toBigDecimalOrNull() ?: return null
        if (d.signum() <= 0) return null
        return d.multiply(BigDecimal(1000)).setScale(0, RoundingMode.HALF_UP).intValueExact()
    }

    /** Parses rupee input such as "70" or "70.50" into paisa. Returns null if invalid. */
    fun parseRupeesToPaisa(text: String): Long? {
        val d = text.trim().toBigDecimalOrNull() ?: return null
        if (d.signum() < 0) return null
        return d.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    /** Plain editable text for a price field: 7000 -> "70", 7050 -> "70.5". */
    fun formatRupeesPlain(paisa: Long): String =
        BigDecimal(paisa).movePointLeft(2).stripTrailingZeros().toPlainString()

    fun formatLitres(ml: Long): String =
        BigDecimal(ml).divide(BigDecimal(1000)).stripTrailingZeros().toPlainString()

    /** "1,200" or "1,200.50": no currency symbol, symbol comes from localized strings. */
    fun formatRupees(paisa: Long): String {
        val negative = paisa < 0
        val abs = Math.abs(paisa)
        val rupees = abs / 100
        val rem = (abs % 100).toInt()
        val grouped = "%,d".format(java.util.Locale.US, rupees)
        val body = if (rem == 0) grouped else "%s.%02d".format(grouped, rem)
        return if (negative) "-$body" else body
    }
}