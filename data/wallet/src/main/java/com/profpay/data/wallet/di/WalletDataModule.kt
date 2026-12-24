package com.profpay.data.wallet.di

import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.data.wallet.api.PublicWalletApi
import com.profpay.data.wallet.api.WalletApi
import com.profpay.core.security.backup.SystemTrxBackupDocuments
import com.profpay.data.wallet.backup.SystemTrxBackupStorage
import com.profpay.data.wallet.local.ActiveWalletManagerImpl
import com.profpay.data.wallet.operation.ReplaceSotOperation
import com.profpay.data.wallet.operation.RevealWalletSeedOperation
import com.profpay.data.wallet.operation.SystemTrxOperation
import com.profpay.data.wallet.repository.ReissueCentralAddressRepositoryImpl
import com.profpay.data.wallet.repository.WalletAddressQueriesImpl
import com.profpay.data.wallet.repository.WalletCreationRepositoryImpl
import com.profpay.data.wallet.repository.WalletGenerationRepositoryImpl
import com.profpay.data.wallet.repository.WalletRepositoryImpl
import com.profpay.data.wallet.security.EmergencyProtection
import com.profpay.data.wallet.security.PrivateKeyProviderImpl
import com.profpay.data.wallet.security.WalletAuthProviderImpl
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.security.repository.EmergencyAccess
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.ReissueCentralAddressRepository
import com.profpay.domain.wallet.repository.WalletAddressQueries
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletGenerationRepository
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.usecase.ReplaceSot
import com.profpay.domain.wallet.usecase.RevealWalletSeed
import com.profpay.domain.wallet.usecase.SystemTrxOperations
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class WalletDataModule {

    @Binds
    abstract fun bindWalletAddressQueries(impl: WalletAddressQueriesImpl): WalletAddressQueries

    @Binds
    @Singleton
    abstract fun bindWalletRepository(impl: WalletRepositoryImpl): WalletRepository

    @Binds
    @Singleton
    abstract fun bindActiveWalletManager(impl: ActiveWalletManagerImpl): ActiveWalletManager

    @Binds
    @Singleton
    abstract fun bindPrivateKeyProvider(impl: PrivateKeyProviderImpl): PrivateKeyProvider

    @Binds
    @Singleton
    abstract fun bindWalletAuthProvider(impl: WalletAuthProviderImpl): WalletAuthProvider

    @Binds
    @Singleton
    abstract fun bindReissueCentralAddressRepository(impl: ReissueCentralAddressRepositoryImpl): ReissueCentralAddressRepository

    @Binds
    @Singleton
    abstract fun bindWalletGenerationRepository(
        impl: WalletGenerationRepositoryImpl
    ): WalletGenerationRepository

    @Binds
    @Singleton
    abstract fun bindWalletCreationRepository(
        impl: WalletCreationRepositoryImpl
    ): WalletCreationRepository

    @Binds
    abstract fun bindReplaceSot(impl: ReplaceSotOperation): ReplaceSot

    @Binds
    abstract fun bindRevealWalletSeed(impl: RevealWalletSeedOperation): RevealWalletSeed

    @Binds
    abstract fun bindSystemTrxOperations(impl: SystemTrxOperation): SystemTrxOperations

    @Binds
    abstract fun bindEmergencyAccess(impl: EmergencyProtection): EmergencyAccess

    @Binds
    abstract fun bindSystemTrxBackupDocuments(impl: SystemTrxBackupStorage): SystemTrxBackupDocuments

    companion object {

        /**
         * Публичный API — без авторизации кошельком.
         * Используется для: создания кошелька, установки центрального адреса.
         */
        @Provides
        @Singleton
        fun providePublicWalletApi(factory: RetrofitFactory): PublicWalletApi =
            factory.createPublicApi(PublicWalletApi::class.java)

        /**
         * Защищённый API — с авторизацией кошельком.
         * Используется для: обновления derived index, получения данных кошелька.
         */
        @Provides
        @Singleton
        fun provideWalletApi(factory: RetrofitFactory): WalletApi =
            factory.createAuthenticatedApi(WalletApi::class.java)
    }
}
