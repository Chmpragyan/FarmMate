package com.example.farmmate.data.local


import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.farmmate.data.local.dao.CustomerDao
import com.example.farmmate.data.local.dao.DeliveryDao
import com.example.farmmate.data.local.dao.FarmDao
import com.example.farmmate.data.local.dao.PaymentDao
import com.example.farmmate.data.local.dao.PriceHistoryDao
import com.example.farmmate.data.local.dao.SyncQueueDao
import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.local.entity.FarmEntity
import com.example.farmmate.data.local.entity.MilkDeliveryEntity
import com.example.farmmate.data.local.entity.PaymentEntity
import com.example.farmmate.data.local.entity.PriceHistoryEntity
import com.example.farmmate.data.local.entity.SyncQueueEntity

@Database(
    entities = [
        FarmEntity::class,
        CustomerEntity::class,
        MilkDeliveryEntity::class,
        PaymentEntity::class,
        PriceHistoryEntity::class,
        SyncQueueEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class FarmMateDatabase : RoomDatabase() {
    abstract fun farmDao(): FarmDao
    abstract fun customerDao(): CustomerDao
    abstract fun deliveryDao(): DeliveryDao
    abstract fun paymentDao(): PaymentDao
    abstract fun priceHistoryDao(): PriceHistoryDao
    abstract fun syncQueueDao(): SyncQueueDao

    companion object {
        const val NAME = "farmmate.db"
        // Add Migration objects here as the schema evolves, e.g. MIGRATION_1_2.
        // Never use fallbackToDestructiveMigration(): it would delete farm records.
    }
}