package com.profpay.core.database.di

import android.content.Context
import androidx.room.Room
import com.profpay.core.common.WalletSpace
import com.profpay.core.database.ACTIVE_WALLET_SELECTION_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_MIGRATION
import com.profpay.core.database.AML_PAYMENT_IDENTITY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_HISTORY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_RETRY_MIGRATION
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.BALANCE_RETRY_MIGRATION
import com.profpay.core.database.HISTORY_MIGRATION
import com.profpay.core.database.INCOMING_PUSH_MIGRATION
import com.profpay.core.database.NOTIFICATION_TARGET_MIGRATION
import com.profpay.core.database.TRANSFER_ATTEMPT_MIGRATION
import com.profpay.core.database.TRANSFER_RESERVATION_MIGRATION
import com.profpay.core.database.WALLET_HISTORY_INDEX_MIGRATION
import com.profpay.core.database.WALLET_SYNC_STATUS_MIGRATION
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
        WalletSpace.fromContext(context).storageName(AppDatabase.DATABASE_NAME),
    ).addMigrations(
        HISTORY_MIGRATION,
        TRANSFER_ATTEMPT_MIGRATION,
        WALLET_SYNC_MIGRATION,
        TRANSFER_RESERVATION_MIGRATION,
        AUTOMATIC_AML_MIGRATION,
        WALLET_HISTORY_INDEX_MIGRATION,
        WALLET_SYNC_STATUS_MIGRATION,
        NOTIFICATION_TARGET_MIGRATION,
        ACTIVE_WALLET_SELECTION_MIGRATION,
        INCOMING_PUSH_MIGRATION,
        BALANCE_RETRY_MIGRATION,
        AUTOMATIC_AML_RETRY_MIGRATION,
        AML_PAYMENT_IDENTITY_MIGRATION,
        AUTOMATIC_AML_HISTORY_MIGRATION,
    ).build()
}
