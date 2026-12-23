package com.profpay.wallet.di

import com.profpay.data.aml.service.AutomaticAmlQueue
import com.profpay.data.transfer.service.IncomingPushQueue
import com.profpay.wallet.notification.WalletQueueNotifications
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface WalletQueueModule {
    @Binds
    fun bindIncomingEffects(implementation: WalletQueueNotifications): IncomingPushQueue.Effects

    @Binds
    fun bindAutomaticAmlNotifications(implementation: WalletQueueNotifications): AutomaticAmlQueue.Notifications
}
