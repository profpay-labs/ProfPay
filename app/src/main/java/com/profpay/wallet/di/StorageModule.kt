package com.profpay.wallet.di

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import com.profpay.core.common.WalletSpace
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.wallet.R
import com.profpay.wallet.initializer.RestoreLocalProfile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageModule {

    @Provides
    fun provideEnrollment(restore: RestoreLocalProfile): WalletEnrollment = restore

    @Provides
    @Singleton
    fun provideSharedPreferences(
        @ApplicationContext context: Context,
    ): SharedPreferences {
        val name = WalletSpace.current.storageName(context.getString(R.string.preference_file_key))

        return context.getSharedPreferences(name, MODE_PRIVATE)
    }
}
