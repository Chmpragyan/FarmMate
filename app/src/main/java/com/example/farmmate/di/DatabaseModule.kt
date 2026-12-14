package com.example.farmmate.di

import android.content.Context
import androidx.room.Room
import com.example.farmmate.data.local.FarmMateDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FarmMateDatabase =
        Room.databaseBuilder(context, FarmMateDatabase::class.java, FarmMateDatabase.NAME).build()

    @Provides fun farmDao(db: FarmMateDatabase) = db.farmDao()
    @Provides fun customerDao(db: FarmMateDatabase) = db.customerDao()
    @Provides fun deliveryDao(db: FarmMateDatabase) = db.deliveryDao()
    @Provides fun paymentDao(db: FarmMateDatabase) = db.paymentDao()
    @Provides fun priceHistoryDao(db: FarmMateDatabase) = db.priceHistoryDao()
    @Provides fun syncQueueDao(db: FarmMateDatabase) = db.syncQueueDao()
}