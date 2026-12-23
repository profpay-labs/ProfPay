package com.profpay.data.transfer.di

import com.profpay.core.network.client.RetrofitFactory
import com.profpay.data.transfer.api.TransferApi
import com.profpay.data.transfer.repository.NotificationRepository
import com.profpay.data.transfer.repository.TransferRepositoryImpl
import com.profpay.data.transfer.service.BalanceCheckerImpl
import com.profpay.data.transfer.service.BalanceRefreshSync
import com.profpay.data.transfer.service.HistorySync
import com.profpay.data.transfer.service.IncomingPushQueue
import com.profpay.data.transfer.service.SotActivation
import com.profpay.data.transfer.service.TransactionProcessor
import com.profpay.domain.transfer.repository.BalanceChecker
import com.profpay.domain.transfer.repository.NotificationOperationLookup
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.transfer.usecase.ActivateSots
import com.profpay.domain.transfer.usecase.ProcessIncomingPushes
import com.profpay.domain.transfer.usecase.RefreshQueuedBalances
import com.profpay.domain.transfer.usecase.WalletTransfers
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object TransferApiModule {

    @Provides
    @Singleton
    fun provideTransferApi(factory: RetrofitFactory): TransferApi =
        factory.createAuthenticatedApi(TransferApi::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class TransferRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindTransferRepository(impl: TransferRepositoryImpl): TransferRepository

    @Binds
    abstract fun bindNotificationOperationLookup(impl: NotificationRepository): NotificationOperationLookup

    @Binds
    @Singleton
    abstract fun bindBalanceChecker(impl: BalanceCheckerImpl): BalanceChecker

    @Binds
    abstract fun bindWalletHistorySync(impl: HistorySync): WalletHistorySync

    @Binds
    abstract fun bindWalletTransfers(impl: TransactionProcessor): WalletTransfers

    @Binds
    abstract fun bindActivateSots(impl: SotActivation): ActivateSots

    @Binds
    abstract fun bindIncomingPushQueue(impl: IncomingPushQueue): ProcessIncomingPushes.Queue

    @Binds
    abstract fun bindBalanceRefreshQueue(impl: BalanceRefreshSync): RefreshQueuedBalances.Queue
}
