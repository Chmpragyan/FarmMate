package com.example.farmmate.data.repository

import androidx.room.withTransaction
import com.example.farmmate.data.local.FarmMateDatabase
import com.example.farmmate.data.local.entity.FarmEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FarmRepository @Inject constructor(private val db: FarmMateDatabase) {

    fun observeFarm(): Flow<FarmEntity?> = db.farmDao().observeFarm()

    /**
     * Returns the local farm, creating an empty one on first launch.
     * Once the backend exists (Phase 3) the farm is replaced by the one returned at sign-in.
     */
    suspend fun ensureFarm(): FarmEntity = db.withTransaction {
        db.farmDao().getFarm() ?: run {
            val now = System.currentTimeMillis()
            val farm = FarmEntity(
                id = UUID.randomUUID().toString(),
                name = "My Farm",
                createdAt = now,
                updatedAt = now,
            )
            db.farmDao().upsert(farm)
            farm
        }
    }

    suspend fun update(name: String, defaultPricePaisa: Int) {
        val farm = ensureFarm()
        db.farmDao().upsert(
            farm.copy(
                name = name.ifBlank { farm.name },
                defaultPricePaisa = defaultPricePaisa,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }
}