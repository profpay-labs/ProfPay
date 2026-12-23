package com.profpay.data.transfer.repository

import android.database.sqlite.SQLiteException
import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.NotificationTransfer
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.domain.transfer.repository.NotificationOperationLookup
import com.profpay.domain.transfer.repository.NotificationOperationLookup.Operation
import javax.inject.Inject
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

class NotificationRepository @Inject constructor(
    private val db: AppDatabase,
) : NotificationOperationLookup {

    override suspend fun isRecorded(key: String): Boolean {
        return try {
            db.getWalletSyncDao().wasShown(key)
        } catch (_: SQLiteException) {
            Log.w("NotificationRepository", "Не удалось проверить уведомление кошелька")
            false
        }
    }

    override suspend fun awaitTransfer(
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
            Log.w("NotificationRepository", "Не удалось открыть операцию из уведомления")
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
