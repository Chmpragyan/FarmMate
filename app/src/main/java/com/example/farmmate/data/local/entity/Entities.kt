package com.example.farmmate.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "farms")
data class FarmEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String? = null,
    val phone: String? = null,
    val currency: String = "NPR",
    @ColumnInfo(name = "default_price_paisa") val defaultPricePaisa: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
    tableName = "customers",
    foreignKeys = [ForeignKey(
        FarmEntity::class,
        ["id"],
        ["farm_id"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [Index("farm_id", "code", unique = true), Index("farm_id", "status")],
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "farm_id") val farmId: String,
    val code: String,
    val name: String,
    val phone: String? = null,
    val address: String? = null,
    @ColumnInfo(name = "default_qty_ml") val defaultQtyMl: Int = 0,
    @ColumnInfo(name = "price_paisa_per_litre") val pricePaisaPerLitre: Int,
    @ColumnInfo(name = "delivery_schedule") val deliverySchedule: String = "MORNING",
    @ColumnInfo(name = "billing_cycle") val billingCycle: String = "MONTHLY",
    val status: String = "ACTIVE",
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: String = "PENDING",
)

@Entity(
    tableName = "milk_deliveries",
    foreignKeys = [ForeignKey(
        CustomerEntity::class,
        ["id"],
        ["customer_id"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [
        Index("customer_id", "delivery_date"),
        Index("farm_id", "delivery_date"),
    ],
)
data class MilkDeliveryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "farm_id") val farmId: String,
    @ColumnInfo(name = "customer_id") val customerId: String,
    /** ISO yyyy-MM-dd in the farm's local calendar. */
    @ColumnInfo(name = "delivery_date") val deliveryDate: String,
    val period: String,
    @ColumnInfo(name = "quantity_ml") val quantityMl: Int,
    /** Price actually charged at the time of delivery. Never rewritten by later price changes. */
    @ColumnInfo(name = "price_paisa_per_litre") val pricePaisaPerLitre: Int,
    @ColumnInfo(name = "total_paisa") val totalPaisa: Long,
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: String = "PENDING",
)

@Entity(
    tableName = "payments",
    foreignKeys = [ForeignKey(
        CustomerEntity::class,
        ["id"],
        ["customer_id"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [
        Index("customer_id", "payment_date"),
        Index("farm_id", "payment_date"),
    ],
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "farm_id") val farmId: String,
    @ColumnInfo(name = "customer_id") val customerId: String,
    @ColumnInfo(name = "payment_date") val paymentDate: String,
    @ColumnInfo(name = "amount_paisa") val amountPaisa: Long,
    val method: String = "CASH",
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: String = "PENDING",
)

@Entity(
    tableName = "price_history",
    foreignKeys = [ForeignKey(
        CustomerEntity::class,
        ["id"],
        ["customer_id"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [Index("customer_id", "effective_from")],
)
data class PriceHistoryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "farm_id") val farmId: String,
    @ColumnInfo(name = "customer_id") val customerId: String,
    @ColumnInfo(name = "price_paisa_per_litre") val pricePaisaPerLitre: Int,
    @ColumnInfo(name = "effective_from") val effectiveFrom: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "sync_status") val syncStatus: String = "PENDING",
)

@Entity(tableName = "sync_queue", indices = [Index("created_at")])
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val operation: String,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    val attempts: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
