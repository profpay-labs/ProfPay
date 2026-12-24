package com.profpay.wallet

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.bugfender.sdk.Bugfender
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.notification.NotificationUtils
import com.profpay.wallet.workers.AutomaticAmlScheduler
import com.profpay.wallet.workers.BalanceRefreshScheduler
import com.profpay.wallet.workers.IncomingPushScheduler
import com.profpay.wallet.workers.PendingTransactionCleanupWorker
import dagger.hilt.android.HiltAndroidApp
import io.sentry.android.core.SentryAndroid
import me.pushy.sdk.Pushy
import me.pushy.sdk.services.PushySocketService
import javax.inject.Inject

@HiltAndroidApp
class App : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var automaticAml: AutomaticAmlScheduler

    @Inject
    lateinit var balanceRefresh: BalanceRefreshScheduler

    @Inject
    lateinit var incomingPush: IncomingPushScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.IS_VERIFICATION_BUILD || WalletSpace.current != WalletSpace.Primary) return

        initializePushNotifications()
        initializeWorkers()
        initializeSentry()
        initializeBugfender()
    }

    private fun initializeSentry() {
        SentryAndroid.init(this) { options ->
            options.tracesSampleRate = 0.3
            options.isEnableAutoSessionTracking = true
            options.isEnableUserInteractionTracing = true
            options.isEnableUserInteractionBreadcrumbs = false
            options.isAttachScreenshot = false
            options.protectWalletTelemetry()
        }
    }

    private fun initializePushNotifications() {
        PushySocketService.setForegroundNotification(NotificationUtils.foregroundNotification(this))
        Pushy.toggleForegroundService(true, this)
        Pushy.listen(this)
    }

    private fun initializeWorkers() {
        PendingTransactionCleanupWorker.schedule(this)
        automaticAml.scheduleRecovery()
        balanceRefresh.scheduleRecovery()
        incomingPush.scheduleRecovery()
    }

    private fun initializeBugfender() {
        if (BuildConfig.BUGFENDER_API_KEY.isBlank()) return

        Bugfender.init(this, BuildConfig.BUGFENDER_API_KEY, false, false)
    }
}
