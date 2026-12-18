package com.example.farmmate.data.local.entity

import com.example.farmmate.domain.MoneyCalculator
import java.time.LocalDate

data class StatementDelivery(
    val id: String,
    val date: String,
    val period: String,
    val quantityMl: Int,
    val pricePaisaPerLitre: Int,
    val totalPaisa: Long,
    val notes: String?,
)

data class StatementPayment(
    val id: String,
    val date: String,
    val amountPaisa: Long,
    val method: String,
    val notes: String?,
)

/**
 * A customer's account for a period.
 * [openingPaisa] is what the customer owed before [from] (earlier sales minus earlier payments).
 * Closing = opening + sales in the period - payments in the period. The amounts on each delivery are the
 * ones stored when it was recorded, so a later price change never alters an old statement.
 */
data class Statement(
    val farmName: String,
    val customerCode: String,
    val customerName: String,
    val phone: String?,
    val address: String?,
    val from: LocalDate,
    val to: LocalDate,
    val deliveries: List<StatementDelivery>,
    val payments: List<StatementPayment>,
    val openingPaisa: Long,
) {
    val totalMl: Long get() = deliveries.sumOf { it.quantityMl.toLong() }
    val salesPaisa: Long get() = deliveries.sumOf { it.totalPaisa }
    val paidPaisa: Long get() = payments.sumOf { it.amountPaisa }
    val closingPaisa: Long get() = MoneyCalculator.balancePaisa(openingPaisa + salesPaisa, paidPaisa)
    val isEmpty: Boolean get() = deliveries.isEmpty() && payments.isEmpty()
}
