package com.profpay.wallet.di

import android.content.Context
import com.profpay.data.user.local.DevicePushToken
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import me.pushy.sdk.Pushy

@Module
@InstallIn(SingletonComponent::class)
internal object PushRegistrationModule {

    @Provides
    fun providePushRegistration(@ApplicationContext context: Context): DevicePushToken =
        DevicePushToken { Pushy.register(context) }
}
