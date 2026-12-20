package com.profpay.wallet.notification

import android.content.Intent
import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.NotificationTransfer
import com.profpay.core.security.lock.AppLockManager
import com.profpay.wallet.presentation.ui.navigation.Route
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class NotificationOpenViewModel @Inject constructor(
    private val db: AppDatabase,
    private val lock: AppLockManager,
) : ViewModel() {
    private val pending = MutableStateFlow<String?>(null)

    fun accept(intent: Intent, privateMode: Boolean, requirePin: () -> Unit) {
        val privateNotice = intent.action == NotificationUtils.OPEN_PRIVATE_EVENT
        if (!privateNotice && intent.action != NotificationUtils.OPEN_EVENT) return

        val key = intent.getStringExtra(NotificationUtils.EVENT_KEY)?.takeIf { it.length in 1..256 } ?: return

        // Закрываем сессию до публикации ключа, даже если приложение уже на экране.
        if (privateNotice || privateMode) requirePin()
        pending.value = key
    }

    fun clearPending() {
        pending.value = null
    }

    suspend fun openWhenUnlocked(open: (Route) -> Unit) {
        // При блокировке отменяем ожидание Room. Нажатие остаётся в памяти до успешного входа.
        combine(pending, lock.isLocked) { key, locked -> key.takeUnless { locked } }
            .collectLatest { key ->
                if (key == null) return@collectLatest

                val target = try {
                    resolve(key)
                } catch (_: SQLiteException) {
                    Sentry.captureMessage("Не удалось открыть операцию из уведомления")
                    Route.WalletDetails
                }

                if (lock.isLocked.value || pending.value != key) return@collectLatest

                if (target != null) open(target)
                pending.compareAndSet(key, null)
            }
    }

    private suspend fun resolve(key: String): Route? {
        // MainActivity экспортирована. Разрешаем только события, зарегистрированные этим профилем.
        if (!db.getWalletSyncDao().wasShown(key)) return null

        val type = key.substringBefore(':')
        val value = key.substringAfter(':')

        return when (type) {
            "login" -> Route.SettingsDevices()
            "deal" -> Route.SmartContractList(value.substringBefore(':').toLongOrNull())
            "contract", "contract-error" -> Route.SmartContractList()
            "aml-ok", "aml-error", "aml-auto" -> transfer(value, aml = true)
            "transfer-ok", "transfer-error" -> transfer(value)
            "operation" -> when (value.substringBefore(':')) {
                "CONTRACT_DEPLOY", "CONTRACT_CALL" -> Route.SmartContractList()
                "AML_CHECK" -> transfer(value.substringAfterLast(':'), aml = true)
                else -> transfer(value.substringAfterLast(':'))
            }
            else -> transfer(type, eventKey = value)
        }
    }

    private suspend fun transfer(txId: String, eventKey: String? = null, aml: Boolean = false): Route {
        if (txId.isBlank()) return Route.WalletDetails

        // Нажатие может опередить запись в историю. Ждём изменения Room без опроса сети.
        val row = withTimeoutOrNull(3_000) {
            db.getTransactionsDao().notificationTransfers(txId)
                .map { rows -> rows.matchTransfer(eventKey, aml) }
                .filterNotNull()
                .first()
        } ?: return Route.WalletDetails

        return if (row.walletId == 0L) {
            Route.CentralAddressTransactionHistory(row.id)
        } else {
            Route.TransactionDetails(row.id, focusAml = aml)
        }
    }
}

internal fun List<NotificationTransfer>.matchTransfer(eventKey: String?, aml: Boolean): NotificationTransfer? {
    if (eventKey != null) {
        return singleOrNull { it.eventKey == eventKey && (it.incoming == true || it.walletId == 0L) }
    }

    if (aml) return singleOrNull { it.incoming == true }

    val sent = filter { it.outgoing == true }

    return sent.singleOrNull { it.eventKey.isEmpty() } ?: sent.singleOrNull()
}
