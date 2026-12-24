package com.profpay.wallet.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.privacy.EmergencyPrivacy
import dagger.hilt.android.AndroidEntryPoint
import io.sentry.Sentry
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@AndroidEntryPoint
class PushReceiver : BroadcastReceiver(), CoroutineScope {
    @Inject
    lateinit var handler: PushEventHandler
    var mapper: PushEventMapper = PushEventMapper()

    private val job = Job()
    override val coroutineContext: CoroutineContext
        get() = Dispatchers.IO + job

    override fun onReceive(context: Context, intent: Intent) {
        if (WalletSpace.current != WalletSpace.Primary) return

        val event = try {
            mapper.map(intent)
        } catch (_: IllegalArgumentException) {
            // Не показываем непроверенный текст и не отправляем содержимое push в журнал.
            Sentry.captureMessage("Некорректный формат push-события")
            return
        }

        if (event == null) {
            if (EmergencyPrivacy.active(context) || intent.hasExtra("newTransactionMessage")) return

            val title = intent.getStringExtra("title")
            val message = intent.getStringExtra("message") ?: intent.getStringExtra("body")

            if (!title.isNullOrBlank() && !message.isNullOrBlank()) {
                NotificationUtils.showNotification(context, title.trim().take(100), message.trim().take(500))
            }

            return
        }

        // При прямом вызове из Pushy нет активного системного broadcast и PendingResult.
        val pendingResult = goAsync()
        launch {
            try {
                handler.handle(context, event)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Sentry.captureMessage("Push processing failed (${error.javaClass.simpleName})")
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
