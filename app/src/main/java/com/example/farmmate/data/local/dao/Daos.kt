package com.example.farmmate.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.local.entity.FarmEntity
import com.example.farmmate.data.local.entity.MilkDeliveryEntity
import com.example.farmmate.data.local.entity.PaymentEntity
import com.example.farmmate.data.local.entity.PriceHistoryEntity
import com.example.farmmate.data.local.entity.SyncQueueEntity
import kotlinx.coroutines.flow.Flow

data class CustomerBalanceRow(
    val customerId: String,
    val name: String,
    val totalMl: Long,
    val salesPaisa: Long,
    val paidPaisa: Long,
)

data class DeliveryWithCustomer(
    val id: String,
    val customerId: String,
    val customerName: String,
    val deliveryDate: String,
    val period: String,
    val quantityMl: Int,
    val pricePaisaPerLitre: Int,
    val totalPaisa: Long,
    val notes: String?,
    val syncStatus: String,
)

data class DaySummaryRow(val day: String, val totalMl: Long, val salesPaisa: Long)

@Dao
interface FarmDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(farm: FarmEntity)

    @Query("SELECT * FROM farms LIMIT 1")
    fun observeFarm(): Flow<FarmEntity?>

    @Query("SELECT * FROM farms LIMIT 1")
    suspend fun getFarm(): FarmEntity?
}

@Dao
interface CustomerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(customer: CustomerEntity)

    @Query("SELECT * FROM customers WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE id = :id AND deleted_at IS NULL")
    fun observeById(id: String): Flow<CustomerEntity?>

    @Query("SELECT * FROM customers WHERE deleted_at IS NULL ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE deleted_at IS NULL AND status = 'ACTIVE' ORDER BY name COLLATE NOCASE")
    fun observeActive(): Flow<List<CustomerEntity>>

    @Query("SELECT COUNT(*) FROM customers WHERE deleted_at IS NULL AND status = 'ACTIVE'")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM customers WHERE farm_id = :farmId")
    suspend fun countIncludingDeleted(farmId: String): Int

    @Query("UPDATE customers SET sync_status = :status WHERE id = :id")
    suspend fun setSyncStatus(id: String, status: String)
}

@Dao
interface DeliveryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(delivery: MilkDeliveryEntity)

    @Query("SELECT * FROM milk_deliveries WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): MilkDeliveryEntity?

    @Query(
        """
        SELECT d.id AS id, d.customer_id AS customerId, c.name AS customerName,
               d.delivery_date AS deliveryDate, d.period AS period,
               d.quantity_ml AS quantityMl, d.price_paisa_per_litre AS pricePaisaPerLitre,
               d.total_paisa AS totalPaisa, d.notes AS notes, d.sync_status AS syncStatus
        FROM milk_deliveries d JOIN customers c ON c.id = d.customer_id
        WHERE d.deleted_at IS NULL
          AND (:customerId IS NULL OR d.customer_id = :customerId)
          AND d.delivery_date BETWEEN :fromDate AND :toDate
        ORDER BY d.delivery_date DESC, d.period ASC, d.created_at DESC
        """
    )
    fun observeFiltered(
        customerId: String?,
        fromDate: String,
        toDate: String
    ): Flow<List<DeliveryWithCustomer>>

    @Query(
        """
        SELECT d.id AS id, d.customer_id AS customerId, c.name AS customerName,
               d.delivery_date AS deliveryDate, d.period AS period,
               d.quantity_ml AS quantityMl, d.price_paisa_per_litre AS pricePaisaPerLitre,
               d.total_paisa AS totalPaisa, d.notes AS notes, d.sync_status AS syncStatus
        FROM milk_deliveries d JOIN customers c ON c.id = d.customer_id
        WHERE d.deleted_at IS NULL
        ORDER BY d.delivery_date DESC, d.created_at DESC
        LIMIT :limit
        """
    )
    fun observeRecent(limit: Int): Flow<List<DeliveryWithCustomer>>

    /** Used for the soft duplicate warning (same customer + date + period). */
    @Query(
        """
        SELECT COALESCE(SUM(quantity_ml), 0) FROM milk_deliveries
        WHERE customer_id = :customerId AND delivery_date = :date AND period = :period
          AND deleted_at IS NULL AND id != :excludeId
        """
    )
    suspend fun existingMlFor(
        customerId: String,
        date: String,
        period: String,
        excludeId: String
    ): Long

    @Query("SELECT COALESCE(SUM(quantity_ml),0) FROM milk_deliveries WHERE delivery_date = :date AND deleted_at IS NULL")
    fun observeMlForDate(date: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(total_paisa),0) FROM milk_deliveries WHERE delivery_date = :date AND deleted_at IS NULL")
    fun observeSalesForDate(date: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(total_paisa),0) FROM milk_deliveries WHERE deleted_at IS NULL")
    fun observeTotalSales(): Flow<Long>

    @Query(
        """
        SELECT delivery_date AS day, SUM(quantity_ml) AS totalMl, SUM(total_paisa) AS salesPaisa
        FROM milk_deliveries
        WHERE deleted_at IS NULL AND delivery_date BETWEEN :fromDate AND :toDate
          AND (:customerId IS NULL OR customer_id = :customerId)
        GROUP BY delivery_date ORDER BY delivery_date
        """
    )
    fun observeDailySummary(
        fromDate: String,
        toDate: String,
        customerId: String?
    ): Flow<List<DaySummaryRow>>

    @Query(
        """
        SELECT c.id AS customerId, c.name AS name,
               COALESCE((SELECT SUM(quantity_ml) FROM milk_deliveries d WHERE d.customer_id = c.id AND d.deleted_at IS NULL), 0) AS totalMl,
               COALESCE((SELECT SUM(total_paisa) FROM milk_deliveries d WHERE d.customer_id = c.id AND d.deleted_at IS NULL), 0) AS salesPaisa,
               COALESCE((SELECT SUM(amount_paisa) FROM payments p WHERE p.customer_id = c.id AND p.deleted_at IS NULL), 0) AS paidPaisa
        FROM customers c WHERE c.deleted_at IS NULL ORDER BY c.name COLLATE NOCASE
        """
    )
    fun observeCustomerBalances(): Flow<List<CustomerBalanceRow>>

    @Query(
        """
        SELECT c.id AS customerId, c.name AS name,
               COALESCE((SELECT SUM(quantity_ml) FROM milk_deliveries d WHERE d.customer_id = c.id AND d.deleted_at IS NULL), 0) AS totalMl,
               COALESCE((SELECT SUM(total_paisa) FROM milk_deliveries d WHERE d.customer_id = c.id AND d.deleted_at IS NULL), 0) AS salesPaisa,
               COALESCE((SELECT SUM(amount_paisa) FROM payments p WHERE p.customer_id = c.id AND p.deleted_at IS NULL), 0) AS paidPaisa
        FROM customers c WHERE c.id = :customerId AND c.deleted_at IS NULL
        """
    )
    fun observeCustomerBalance(customerId: String): Flow<CustomerBalanceRow?>

    @Query(
        """
    SELECT * FROM milk_deliveries
    WHERE customer_id = :customerId
      AND delivery_date BETWEEN :fromDate AND :toDate
      AND deleted_at IS NULL
    ORDER BY delivery_date ASC, period ASC, created_at ASC
    """
    )
    suspend fun listForCustomerBetween(
        customerId: String,
        fromDate: String,
        toDate: String
    ): List<MilkDeliveryEntity>

    @Query(
        """
    SELECT COALESCE(SUM(total_paisa), 0)
    FROM milk_deliveries
    WHERE customer_id = :customerId
      AND delivery_date < :fromDate
      AND deleted_at IS NULL
    """
    )
    suspend fun salesBefore(
        customerId: String,
        fromDate: String
    ): Long
}

@Dao
interface PaymentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(payment: PaymentEntity)

    @Query("SELECT * FROM payments WHERE id = :id AND deleted_at IS NULL")
    suspend fun getById(id: String): PaymentEntity?

    @Query("SELECT * FROM payments WHERE deleted_at IS NULL ORDER BY payment_date DESC, created_at DESC")
    fun observeAll(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE customer_id = :customerId AND deleted_at IS NULL ORDER BY payment_date DESC, created_at DESC")
    fun observeForCustomer(customerId: String): Flow<List<PaymentEntity>>

    @Query("SELECT COALESCE(SUM(amount_paisa),0) FROM payments WHERE deleted_at IS NULL")
    fun observeTotalReceived(): Flow<Long>

    @Query(
        """
        SELECT COALESCE(SUM(amount_paisa),0) FROM payments
        WHERE deleted_at IS NULL AND payment_date BETWEEN :fromDate AND :toDate
          AND (:customerId IS NULL OR customer_id = :customerId)
        """
    )
    fun observeReceivedBetween(fromDate: String, toDate: String, customerId: String?): Flow<Long>

    // Returns payments for a specific customer within an inclusive date range.
    @Query(
        """
        SELECT * FROM payments
        WHERE customer_id = :customerId
          AND payment_date BETWEEN :fromDate AND :toDate
          AND deleted_at IS NULL
        ORDER BY payment_date ASC, created_at ASC
        """
    )
    suspend fun listForCustomerBetween(
        customerId: String,
        fromDate: String,
        toDate: String
    ): List<PaymentEntity>

    // Returns total payments made before the selected start date.
    @Query(
        """
        SELECT COALESCE(SUM(amount_paisa), 0)
        FROM payments
        WHERE customer_id = :customerId
          AND payment_date < :fromDate
          AND deleted_at IS NULL
        """
    )
    suspend fun paidBefore(
        customerId: String,
        fromDate: String
    ): Long
}

@Dao
interface PriceHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: PriceHistoryEntity)

    @Query("SELECT * FROM price_history WHERE customer_id = :customerId ORDER BY effective_from DESC, created_at DESC")
    fun observeForCustomer(customerId: String): Flow<List<PriceHistoryEntity>>
}

@Dao
interface SyncQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncQueueEntity)

    @Query("SELECT * FROM sync_queue ORDER BY created_at ASC LIMIT :limit")
    suspend fun nextBatch(limit: Int): List<SyncQueueEntity>

    @Query("DELETE FROM sync_queue WHERE id = :id")
    suspend fun remove(id: String)

    @Query("UPDATE sync_queue SET attempts = attempts + 1, last_error = :error WHERE id = :id")
    suspend fun markFailed(id: String, error: String?)

    @Query("SELECT COUNT(*) FROM sync_queue")
    fun observePendingCount(): Flow<Int>
}
