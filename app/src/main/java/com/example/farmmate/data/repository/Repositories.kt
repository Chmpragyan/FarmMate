package com.example.farmmate.data.repository

import androidx.room.withTransaction
import com.example.farmmate.data.local.FarmMateDatabase
import com.example.farmmate.data.local.dao.CustomerBalanceRow
import com.example.farmmate.data.local.dao.CustomerPeriodRow
import com.example.farmmate.data.local.dao.DaySummaryRow
import com.example.farmmate.data.local.dao.DeliveryWithCustomer
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.local.entity.MilkDeliveryEntity
import com.example.farmmate.data.local.entity.PaymentEntity
import com.example.farmmate.data.local.entity.PriceHistoryEntity
import com.example.farmmate.data.local.entity.SyncQueueEntity
import com.example.farmmate.domain.MoneyCalculator
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Writes a queue row for an entity. Must be called inside the same transaction as the data write. */
internal suspend fun FarmMateDatabase.enqueue(
    entityType: String,
    entityId: String,
    operation: String,
    payload: JSONObject,
    now: Long,
) {
    syncQueueDao().enqueue(
        SyncQueueEntity(
            id = UUID.randomUUID().toString(),
            entityType = entityType,
            entityId = entityId,
            operation = operation,
            payloadJson = payload.toString(),
            createdAt = now,
        )
    )
}

sealed interface SaveResult {
    data object Saved : SaveResult
    data class Invalid(val reason: String) : SaveResult
}

@Singleton
class CustomerRepository @Inject constructor(private val db: FarmMateDatabase) {

    fun observeAll(): Flow<List<CustomerEntity>> = db.customerDao().observeAll()
    fun observeActive(): Flow<List<CustomerEntity>> = db.customerDao().observeActive()
    fun observeActiveCount(): Flow<Int> = db.customerDao().observeActiveCount()
    suspend fun get(id: String): CustomerEntity? = db.customerDao().getById(id)
    suspend fun nextCode(farmId: String): String =
        "C" + (db.customerDao().countIncludingDeleted(farmId) + 1).toString().padStart(3, '0')
    fun observe(id: String): Flow<CustomerEntity?> = db.customerDao().observeById(id)
    fun observePriceHistory(customerId: String): Flow<List<PriceHistoryEntity>> =
        db.priceHistoryDao().observeForCustomer(customerId)

    /**
     * Creates or updates a customer. If the price changed, a price_history row is added;
     * existing deliveries are untouched because they store their own price.
     */
    suspend fun save(customer: CustomerEntity, today: String, now: Long = System.currentTimeMillis()): SaveResult {
        if (customer.name.isBlank()) return SaveResult.Invalid("name")
        if (customer.pricePaisaPerLitre < 0) return SaveResult.Invalid("price")
        if (customer.defaultQtyMl < 0) return SaveResult.Invalid("quantity")

        db.withTransaction {
            val existing = db.customerDao().getById(customer.id)
            val toSave = customer.copy(
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                syncStatus = "PENDING",
            )
            db.customerDao().upsert(toSave)
            if (existing == null || existing.pricePaisaPerLitre != toSave.pricePaisaPerLitre) {
                val ph = PriceHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    farmId = toSave.farmId,
                    customerId = toSave.id,
                    pricePaisaPerLitre = toSave.pricePaisaPerLitre,
                    effectiveFrom = today,
                    createdAt = now,
                )
                db.priceHistoryDao().upsert(ph)
                db.enqueue(
                    "price_history", ph.id, "UPSERT",
                    JSONObject()
                        .put("id", ph.id).put("customerId", ph.customerId)
                        .put("pricePaisaPerLitre", ph.pricePaisaPerLitre)
                        .put("effectiveFrom", ph.effectiveFrom),
                    now,
                )
            }
            db.enqueue("customer", toSave.id, "UPSERT", toSave.toJson(), now)
        }
        return SaveResult.Saved
    }

    /** Deactivate keeps the customer and all history; hidden from quick entry. */
    suspend fun setActive(id: String, active: Boolean, now: Long = System.currentTimeMillis()) {
        db.withTransaction {
            val c = db.customerDao().getById(id) ?: return@withTransaction
            val updated = c.copy(
                status = if (active) "ACTIVE" else "INACTIVE",
                updatedAt = now,
                syncStatus = "PENDING",
            )
            db.customerDao().upsert(updated)
            db.enqueue("customer", id, "UPSERT", updated.toJson(), now)
        }
    }

    /** Soft delete. Deliveries and payments are preserved for the records. */
    suspend fun delete(id: String, now: Long = System.currentTimeMillis()) {
        db.withTransaction {
            val c = db.customerDao().getById(id) ?: return@withTransaction
            val updated = c.copy(deletedAt = now, updatedAt = now, syncStatus = "PENDING")
            db.customerDao().upsert(updated)
            db.enqueue("customer", id, "DELETE", JSONObject().put("id", id).put("deletedAt", now), now)
        }
    }
}

private fun CustomerEntity.toJson(): JSONObject = JSONObject()
    .put("id", id).put("code", code).put("name", name)
    .put("phone", phone ?: JSONObject.NULL).put("address", address ?: JSONObject.NULL)
    .put("defaultQtyMl", defaultQtyMl).put("pricePaisaPerLitre", pricePaisaPerLitre)
    .put("deliverySchedule", deliverySchedule).put("billingCycle", billingCycle)
    .put("status", status).put("notes", notes ?: JSONObject.NULL)
    .put("updatedAt", updatedAt)

@Singleton
class DeliveryRepository @Inject constructor(private val db: FarmMateDatabase) {

    fun observeFiltered(customerId: String?, fromDate: String, toDate: String): Flow<List<DeliveryWithCustomer>> =
        db.deliveryDao().observeFiltered(customerId, fromDate, toDate)

    fun observeRecent(limit: Int = 10): Flow<List<DeliveryWithCustomer>> = db.deliveryDao().observeRecent(limit)
    fun observeTotalSales(): Flow<Long> = db.deliveryDao().observeTotalSales()
    suspend fun get(id: String): MilkDeliveryEntity? = db.deliveryDao().getById(id)
    fun observeMlForDate(date: String): Flow<Long> = db.deliveryDao().observeMlForDate(date)
    fun observeCountForDate(date: String): Flow<Int> = db.deliveryDao().observeCountForDate(date)
    fun observeMlBetween(fromDate: String, toDate: String): Flow<Long> = db.deliveryDao().observeMlBetween(fromDate, toDate)
    fun observeSalesForDate(date: String): Flow<Long> = db.deliveryDao().observeSalesForDate(date)
    fun observeDailySummary(from: String, to: String, customerId: String?): Flow<List<DaySummaryRow>> =
        db.deliveryDao().observeDailySummary(from, to, customerId)
    fun observeCustomerBalances(): Flow<List<CustomerBalanceRow>> = db.deliveryDao().observeCustomerBalances()
    fun observeCustomerPeriodRows(from: String, to: String, customerId: String?): Flow<List<CustomerPeriodRow>> =
        db.deliveryDao().observeCustomerPeriodRows(from, to, customerId)
    suspend fun observeForDatePeriod(date: String, period: String): Flow<List<MilkDeliveryEntity>> =
        db.deliveryDao().observeForDatePeriod(date, period)
    fun observeCustomerBalance(customerId: String): Flow<CustomerBalanceRow?> =
        db.deliveryDao().observeCustomerBalance(customerId)

    /** Millilitres already recorded for this customer/date/period, for the soft duplicate warning. */
    suspend fun existingMl(customerId: String, date: String, period: String, excludeId: String = ""): Long =
        db.deliveryDao().existingMlFor(customerId, date, period, excludeId)

    /**
     * Records or edits a delivery. The total is computed here from quantity and the price
     * given (the price in force at delivery time), then stored permanently.
     */
    suspend fun save(
        id: String?,
        farmId: String,
        customerId: String,
        date: String,
        period: String,
        quantityMl: Int,
        pricePaisaPerLitre: Int,
        notes: String?,
        now: Long = System.currentTimeMillis(),
    ): SaveResult {
        if (quantityMl <= 0) return SaveResult.Invalid("quantity")
        if (pricePaisaPerLitre < 0) return SaveResult.Invalid("price")

        val rowId = id ?: UUID.randomUUID().toString()
        db.withTransaction {
            val existing = id?.let { db.deliveryDao().getById(it) }
            val entity = MilkDeliveryEntity(
                id = rowId,
                farmId = farmId,
                customerId = customerId,
                deliveryDate = date,
                period = period,
                quantityMl = quantityMl,
                pricePaisaPerLitre = pricePaisaPerLitre,
                totalPaisa = MoneyCalculator.deliveryTotalPaisa(quantityMl, pricePaisaPerLitre),
                notes = notes?.takeIf { it.isNotBlank() },
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                syncStatus = "PENDING",
            )
            db.deliveryDao().upsert(entity)
            db.enqueue(
                "delivery", rowId, "UPSERT",
                JSONObject()
                    .put("id", rowId).put("customerId", customerId)
                    .put("deliveryDate", date).put("period", period)
                    .put("quantityMl", quantityMl).put("pricePaisaPerLitre", pricePaisaPerLitre)
                    .put("totalPaisa", entity.totalPaisa)
                    .put("notes", entity.notes ?: JSONObject.NULL)
                    .put("updatedAt", now),
                now,
            )
        }
        return SaveResult.Saved
    }

    suspend fun delete(id: String, now: Long = System.currentTimeMillis()) {
        db.withTransaction {
            val d = db.deliveryDao().getById(id) ?: return@withTransaction
            db.deliveryDao().upsert(d.copy(deletedAt = now, updatedAt = now, syncStatus = "PENDING"))
            db.enqueue("delivery", id, "DELETE", JSONObject().put("id", id).put("deletedAt", now), now)
        }
    }
}

@Singleton
class PaymentRepository @Inject constructor(private val db: FarmMateDatabase) {

    fun observeAll(): Flow<List<PaymentEntity>> = db.paymentDao().observeAll()
    fun observeForCustomer(customerId: String): Flow<List<PaymentEntity>> =
        db.paymentDao().observeForCustomer(customerId)
    fun observeTotalReceived(): Flow<Long> = db.paymentDao().observeTotalReceived()
    fun observeReceivedBetween(from: String, to: String, customerId: String?): Flow<Long> =
        db.paymentDao().observeReceivedBetween(from, to, customerId)

    /** Payments never modify any delivery row. */
    suspend fun save(
        id: String?,
        farmId: String,
        customerId: String,
        date: String,
        amountPaisa: Long,
        method: String,
        notes: String?,
        now: Long = System.currentTimeMillis(),
    ): SaveResult {
        if (amountPaisa <= 0) return SaveResult.Invalid("amount")

        val rowId = id ?: UUID.randomUUID().toString()
        db.withTransaction {
            val existing = id?.let { db.paymentDao().getById(it) }
            val entity = PaymentEntity(
                id = rowId,
                farmId = farmId,
                customerId = customerId,
                paymentDate = date,
                amountPaisa = amountPaisa,
                method = method,
                notes = notes?.takeIf { it.isNotBlank() },
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                syncStatus = "PENDING",
            )
            db.paymentDao().upsert(entity)
            db.enqueue(
                "payment", rowId, "UPSERT",
                JSONObject()
                    .put("id", rowId).put("customerId", customerId)
                    .put("paymentDate", date).put("amountPaisa", amountPaisa)
                    .put("method", method).put("notes", entity.notes ?: JSONObject.NULL)
                    .put("updatedAt", now),
                now,
            )
        }
        return SaveResult.Saved
    }

    suspend fun delete(id: String, now: Long = System.currentTimeMillis()) {
        db.withTransaction {
            val p = db.paymentDao().getById(id) ?: return@withTransaction
            db.paymentDao().upsert(p.copy(deletedAt = now, updatedAt = now, syncStatus = "PENDING"))
            db.enqueue("payment", id, "DELETE", JSONObject().put("id", id).put("deletedAt", now), now)
        }
    }
}