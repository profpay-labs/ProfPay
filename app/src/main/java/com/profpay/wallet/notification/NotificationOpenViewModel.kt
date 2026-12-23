package com.profpay.wallet.notification

import android.content.Intent
import androidx.lifecycle.ViewModel
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.repository.NotificationOperationLookup
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

@HiltViewModel
class NotificationOpenViewModel @Inject internal constructor(
    private val notifications: NotificationOperationLookup,
    private val lock: AppLockManager,
) : ViewModel() {
    private class Tap(val key: String)

    private val pending = MutableStateFlow<Tap?>(null)

    fun accept(intent: Intent, privateMode: Boolean, requirePin: () -> Unit) {
        val privateNotice = intent.action == NotificationUtils.OPEN_PRIVATE_EVENT
        if (!privateNotice && intent.action != NotificationUtils.OPEN_EVENT) return

        val key = intent.getStringExtra(NotificationUtils.EVENT_KEY)?.takeIf { it.length in 1..256 } ?: return

        // Закрываем сессию до публикации ключа, даже если приложение уже на экране.
        if (privateNotice || privateMode) requirePin()
        pending.value = Tap(key)
    }

    fun clearPending() {
        pending.value = null
    }

    internal suspend fun openWhenUnlocked(open: (NotificationTarget) -> Unit) {
        // При блокировке отменяем ожидание Room. Нажатие остаётся в памяти до успешного входа.
        combine(pending, lock.unlockedSession, ::Pair).collectLatest { (tap, session) ->
            if (tap == null || session == null) return@collectLatest
            if (pending.value !== tap || lock.unlockedSession.value !== session) return@collectLatest

            val target = resolve(tap.key)

            if (lock.unlockedSession.value !== session || !pending.compareAndSet(tap, null)) return@collectLatest
            if (target != null) open(target)
        }
    }

    private suspend fun resolve(key: String): NotificationTarget? {
        // MainActivity экспортирована. Разрешаем только события, зарегистрированные этим профилем.
        if (!notifications.isRecorded(key)) return null

        val type = key.substringBefore(':')
        val value = key.substringAfter(':')

        return when (type) {
            "login" -> NotificationTarget.Devices
            "deal" -> NotificationTarget.Contract(value.substringBefore(':').toLongOrNull())
            "contract", "contract-error" -> NotificationTarget.Contract()
            "aml-ok", "aml-error", "aml-auto" -> transfer(key, value.substringBefore(':'), aml = true)
            "transfer-ok", "transfer-error" -> transfer(key, value)
            "operation" -> when (value.substringBefore(':')) {
                "CONTRACT_DEPLOY", "CONTRACT_CALL" -> NotificationTarget.Contract()
                "AML_CHECK" -> transfer(key, value.substringAfterLast(':'), aml = true)
                else -> transfer(key, value.substringAfterLast(':'))
            }

            else -> transfer(key, type, eventKey = value)
        }
    }

    private suspend fun transfer(
        key: String,
        txId: String,
        eventKey: String? = null,
        aml: Boolean = false,
    ): NotificationTarget {
        val operation = notifications.awaitTransfer(key, txId, incoming = eventKey != null || aml, eventKey = eventKey)
            ?: return NotificationTarget.WalletHistory

        return if (operation.systemTrx) {
            NotificationTarget.SystemTrxTransfer(operation.id)
        } else {
            NotificationTarget.Transfer(operation.id, focusAml = aml)
        }
    }
}
