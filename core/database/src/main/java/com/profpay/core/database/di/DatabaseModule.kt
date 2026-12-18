package com.profpay.core.database.di

import android.content.Context
import androidx.room.Room
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.HISTORY_MIGRATION
import com.profpay.core.database.TRANSFER_ATTEMPT_MIGRATION
import com.profpay.core.database.WALLET_SYNC_MIGRATION
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        AppDatabase.DATABASE_NAME,
    ).addMigrations(HISTORY_MIGRATION, TRANSFER_ATTEMPT_MIGRATION, WALLET_SYNC_MIGRATION).build()
}
