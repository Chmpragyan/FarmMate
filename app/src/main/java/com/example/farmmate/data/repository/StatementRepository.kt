package com.example.farmmate.data.repository

import androidx.room.withTransaction
import com.example.farmmate.data.local.FarmMateDatabase
import com.example.farmmate.data.local.entity.Statement
import com.example.farmmate.data.local.entity.StatementDelivery
import com.example.farmmate.data.local.entity.StatementPayment
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StatementRepository @Inject constructor(private val db: FarmMateDatabase) {

    /** Builds a customer's statement for [from]..[to] (inclusive) from one consistent read of the database. */
    suspend fun build(customerId: String, from: LocalDate, to: LocalDate): Statement? =
        db.withTransaction<Statement?> {
            val customer = db.customerDao().getById(customerId) ?: return@withTransaction null
            val farm = db.farmDao().getFarm()
            val fromIso = from.toString()
            val toIso = to.toString()

            val deliveries = db.deliveryDao().listForCustomerBetween(customerId, fromIso, toIso)
            val payments = db.paymentDao().listForCustomerBetween(customerId, fromIso, toIso)
            val opening = db.deliveryDao().salesBefore(customerId, fromIso) -
                    db.paymentDao().paidBefore(customerId, fromIso)

            Statement(
                farmName = farm?.name.orEmpty(),
                customerCode = customer.code,
                customerName = customer.name,
                phone = customer.phone,
                address = customer.address,
                from = from,
                to = to,
                deliveries = deliveries.map {
                    StatementDelivery(
                        it.id,
                        it.deliveryDate,
                        it.period,
                        it.quantityMl,
                        it.pricePaisaPerLitre,
                        it.totalPaisa,
                        it.notes
                    )
                },
                payments = payments.map {
                    StatementPayment(it.id, it.paymentDate, it.amountPaisa, it.method, it.notes)
                },
                openingPaisa = opening,
            )
        }
}