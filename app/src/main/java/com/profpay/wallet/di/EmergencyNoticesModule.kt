package com.profpay.wallet.di

import android.content.Context
import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import com.profpay.feature.settings.security.emergency.EmergencyNotices
import com.profpay.wallet.notification.EmergencyNotificationPrivacy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object EmergencyNoticesModule {
    @Provides
    fun emergencyNotices(
        @ApplicationContext context: Context,
        amlSettings: AutoAmlSettingsRepository,
    ): EmergencyNotices =
        object : EmergencyNotices {
            override fun suppress() = EmergencyNotificationPrivacy.suppress(context)
            override fun resume() = EmergencyNotificationPrivacy.resume(context, amlSettings::resetSince)
        }
}
