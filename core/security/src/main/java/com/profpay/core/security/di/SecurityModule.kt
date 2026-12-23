package com.profpay.core.security.di

import android.content.Context
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.KeystoreCryptoManager
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.WalletBackgroundAccess
import com.profpay.domain.security.repository.WalletPrivacy
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SecurityModule {

    @Binds
    @Singleton
    abstract fun bindPinManager(impl: PinManagerImpl): PinManager

    @Binds
    @Singleton
    abstract fun bindCryptoManager(
        impl: KeystoreCryptoManager
    ): CryptoManager

    companion object {
        @Provides
        fun provideWalletBackgroundAccess(): WalletBackgroundAccess =
            WalletBackgroundAccess { WalletSpace.current == WalletSpace.Primary }

        @Provides
        fun provideWalletPrivacy(@ApplicationContext context: Context): WalletPrivacy =
            WalletPrivacy { EmergencyPrivacy.active(context) }
    }
}
