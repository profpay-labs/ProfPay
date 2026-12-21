package com.profpay.wallet.notification

import android.database.sqlite.SQLiteException
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.NotificationTransfer
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import io.sentry.Sentry
import javax.inject.Inject
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

internal class NotificationRepository @Inject constructor(
    private val db: AppDatabase,
) {
    data class Operation(val id: Long, val systemTrx: Boolean)

    suspend fun wasShown(key: String): Boolean {
        return try {
            db.getWalletSyncDao().wasShown(key)
        } catch (_: SQLiteException) {
            Sentry.captureMessage("Не удалось проверить уведомление кошелька")
            false
        }
    }

    suspend fun awaitTransfer(
        key: String,
        txId: String,
        incoming: Boolean,
        eventKey: String?,
    ): Operation? {
        if (txId.isBlank()) return null

        return try {
            val notice = db.getWalletSyncDao().shownNotification(key) ?: return null

            // Слушаем Room. Событие может быть доставлено раньше записи в историю.
            val row = withTimeoutOrNull(TRANSFER_WAIT_MS) {
                db.getTransactionsDao().notificationTransfers(txId)
                    .map { rows -> matchTransfer(rows, notice.transfer, incoming, eventKey) }
                    .filterNotNull()
                    .first()
            }

            row?.let { Operation(it.id, systemTrx = it.walletId == 0L) }
        } catch (_: SQLiteException) {
            Sentry.captureMessage("Не удалось открыть операцию из уведомления")
            null
        }
    }

    private fun matchTransfer(
        rows: List<NotificationTransfer>,
        hint: NotificationTransferHint?,
        incoming: Boolean,
        eventKey: String?,
    ): NotificationTransfer? {
        val matches = rows.filter { row ->
            when {
                eventKey != null && row.eventKey != eventKey -> false
                incoming -> row.incoming == true || (eventKey != null && row.walletId == 0L)
                else -> row.outgoing == true
            } && row.matches(hint)
        }

        if (incoming) return matches.singleOrNull()

        // У исходящего перевода может быть локальная запись отправки без индекса события.
        return matches.singleOrNull { it.eventKey.isEmpty() } ?: matches.singleOrNull()
    }

    private fun NotificationTransfer.matches(hint: NotificationTransferHint?): Boolean =
        hint == null || (
            (hint.walletId == null || walletId == hint.walletId) &&
                (hint.sender == null || sender == hint.sender) &&
                (hint.recipient == null || recipient == hint.recipient) &&
                (hint.token == null || token == hint.token) &&
                (hint.amount == null || amount == hint.amount)
            )

    private companion object {
        const val TRANSFER_WAIT_MS = 15_000L
    }
}
