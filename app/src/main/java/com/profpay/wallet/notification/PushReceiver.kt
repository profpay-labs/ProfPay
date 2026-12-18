package com.profpay.wallet.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject
import io.sentry.Sentry
import kotlin.coroutines.CoroutineContext

@AndroidEntryPoint
class PushReceiver : BroadcastReceiver(), CoroutineScope {
    @Inject
    lateinit var handler: PushEventHandler
    var mapper: PushEventMapper = PushEventMapper()

    private val job = Job()
    override val coroutineContext: CoroutineContext
        get() = Dispatchers.IO + job

    override fun onReceive(context: Context, intent: Intent) {
        val event = runCatching { mapper.map(intent) }.getOrElse { error ->
            Sentry.captureException(error)
            null
        }

        if (event == null) {
            if (intent.hasExtra("newTransactionMessage")) return
            val title = intent.getStringExtra("title")
            val message = intent.getStringExtra("message")
            if (!title.isNullOrBlank() && !message.isNullOrBlank()) {
                NotificationUtils.showNotification(context, title, message)
            }
            return
        }

        // Pushy can invoke onReceive directly via reflection; there is no active
        // Android broadcast (and no PendingResult) in that case.
        val pendingResult = goAsync()
        launch {
            try {
                handler.handle(context, event, intent)
            } catch (error: Exception) {
                Sentry.captureException(error)
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
