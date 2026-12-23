package com.profpay.wallet.di

import com.profpay.core.security.profile.ProfileSynchronization
import com.profpay.feature.settings.security.recovery.ProfileRecovery
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal object ProfileRecoveryModule {

    @Provides
    fun provideProfileSynchronizer(restore: ProfileSynchronization): ProfileRecovery.Synchronizer =
        ProfileRecovery.Synchronizer(restore::synchronize)
}
