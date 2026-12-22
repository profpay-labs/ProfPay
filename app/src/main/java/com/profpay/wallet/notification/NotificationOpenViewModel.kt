package com.profpay.wallet.notification

import android.content.Intent
import androidx.lifecycle.ViewModel
import com.profpay.core.security.lock.AppLockManager
import com.profpay.wallet.presentation.ui.navigation.Route
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

@HiltViewModel
class NotificationOpenViewModel @Inject internal constructor(
    private val notifications: NotificationRepository,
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

    suspend fun openWhenUnlocked(open: (Route) -> Unit) {
        // При блокировке отменяем ожидание Room. Нажатие остаётся в памяти до успешного входа.
        combine(pending, lock.unlockedSession, ::Pair).collectLatest { (tap, session) ->
            if (tap == null || session == null) return@collectLatest
            if (pending.value !== tap || lock.unlockedSession.value !== session) return@collectLatest

            val target = resolve(tap.key)

            if (lock.unlockedSession.value !== session || !pending.compareAndSet(tap, null)) return@collectLatest
            if (target != null) open(target)
        }
    }

    private suspend fun resolve(key: String): Route? {
        // MainActivity экспортирована. Разрешаем только события, зарегистрированные этим профилем.
        if (!notifications.wasShown(key)) return null

        val type = key.substringBefore(':')
        val value = key.substringAfter(':')

        return when (type) {
            "login" -> Route.SettingsDevices()
            "deal" -> Route.SmartContractList(value.substringBefore(':').toLongOrNull())
            "contract", "contract-error" -> Route.SmartContractList()
            "aml-ok", "aml-error", "aml-auto" -> transfer(key, value.substringBefore(':'), aml = true)
            "transfer-ok", "transfer-error" -> transfer(key, value)
            "operation" -> when (value.substringBefore(':')) {
                "CONTRACT_DEPLOY", "CONTRACT_CALL" -> Route.SmartContractList()
                "AML_CHECK" -> transfer(key, value.substringAfterLast(':'), aml = true)
                else -> transfer(key, value.substringAfterLast(':'))
            }

            else -> transfer(key, type, eventKey = value)
        }
    }

    private suspend fun transfer(key: String, txId: String, eventKey: String? = null, aml: Boolean = false): Route {
        val operation = notifications.awaitTransfer(key, txId, incoming = eventKey != null || aml, eventKey = eventKey)
            ?: return Route.WalletDetails

        return if (operation.systemTrx) {
            Route.CentralAddressTransactionHistory(operation.id)
        } else {
            Route.TransactionDetails(operation.id, focusAml = aml)
        }
    }
}
