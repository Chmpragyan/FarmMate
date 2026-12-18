package com.example.farmmate.data.backup

import com.example.farmmate.data.local.entity.CustomerEntity
import com.example.farmmate.data.local.entity.FarmEntity
import com.example.farmmate.data.local.entity.MilkDeliveryEntity
import com.example.farmmate.data.local.entity.PaymentEntity
import com.example.farmmate.data.local.entity.PriceHistoryEntity

/** Everything that is saved in a backup file. Soft-deleted rows are included so history is never lost. */
data class BackupContents(
    val exportedAt: Long,
    val farm: FarmEntity?,
    val customers: List<CustomerEntity>,
    val priceHistory: List<PriceHistoryEntity>,
    val deliveries: List<MilkDeliveryEntity>,
    val payments: List<PaymentEntity>,
)

class BackupException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** Not a FarmMate backup, damaged, or its numbers do not add up. */
        INVALID,

        /** Made by a newer version of the app than this one. */
        NEWER_VERSION,
    }
}