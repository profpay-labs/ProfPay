package com.profpay.data.transfer.service

import androidx.room.withTransaction
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.HistoryCursor
import com.profpay.core.database.entities.wallet.WalletSync
import com.profpay.core.tron.model.InternalTransferKey
import com.profpay.data.transfer.api.HistoryPage
import javax.inject.Inject
import kotlin.time.Duration.Companion.hours

internal fun HistoryPage.validate(address: String, after: Long) {
    require(this.address == address && (!hasMore || transfers.isNotEmpty()))
    var last = after
    for (event in transfers) {
        require(event.id > last && event.blockHeight > 0 && event.timestamp > 0)
        require(TX_ID.matches(event.txId) && event.eventKey.isNotBlank())
        require(event.token in setOf("USDT", "TRX") && event.amount.toBigInteger().signum() > 0)
        if (event.eventKey.startsWith(InternalTransferKey.PREFIX)) {
            require(event.token == "TRX" && InternalTransferKey.isValid(event.eventKey))
        }
        last = event.id
    }
}

private val TX_ID = Regex("[0-9a-f]{64}")

internal class HistoryStore @Inject constructor(
    private val db: AppDatabase,
    private val transfers: ConfirmedTransferStore,
) {
    private val dao get() = db.getTransactionsDao()

    val sync get() = db.getWalletSyncDao()
    val attempts get() = db.getTransferAttemptDao()

    suspend fun requestBalances(owner: String, walletId: Long) = db.withTransaction {
        val targets = buildList {
            for (address in sync.addresses(walletId)) {
                add(BalanceRefresh(owner, address, "TRX"))
                add(BalanceRefresh(owner, address, "USDT"))
            }
            sync.central()?.let { add(BalanceRefresh(it, it, "TRX")) }
        }
        sync.enqueue(targets)
    }

    suspend fun recordHistory(owner: String, successful: Boolean) = db.withTransaction {
        val previous = state(owner)
        sync.save(
            previous.copy(
                lastSuccessAt = if (successful) System.currentTimeMillis() else previous.lastSuccessAt,
                unavailable = !successful,
            ),
        )
    }

    suspend fun recordBalances(owner: String, successful: Boolean) = db.withTransaction {
        val previous = state(owner)
        val complete = successful && sync.pendingWalletBalances(owner, sync.central()).isEmpty()
        sync.save(
            previous.copy(
                balanceLastSuccessAt = if (complete) System.currentTimeMillis() else previous.balanceLastSuccessAt,
                balanceUnavailable = !complete,
            ),
        )
    }

    suspend fun recordReserve(owner: String, address: String, successful: Boolean) = db.withTransaction {
        if (sync.central() != address) return@withTransaction

        val previous = state(owner)
        val complete = successful && sync.pendingReserveBalance(owner, address).isEmpty()
        val lastSuccess = previous.reserveLastSuccessAt.takeIf { previous.reserveAddress == address }
        sync.save(
            previous.copy(
                reserveAddress = address,
                reserveLastSuccessAt = if (complete) System.currentTimeMillis() else lastSuccess,
                reserveUnavailable = !complete,
            ),
        )
    }

    private suspend fun state(owner: String) = sync.load(owner) ?: WalletSync(owner, null, false)

    suspend fun position(address: String): Long = dao.historyPosition(address) ?: 0L

    suspend fun save(
        address: String,
        after: Long,
        page: HistoryPage,
        historyAmlWalletId: Long? = null,
        autoAmlSince: () -> Long? = { null },
    ): Boolean {
        page.validate(address, after)
        if (page.transfers.isEmpty()) return false

        // При отмене синхронизации операции, задания и курсор откатятся вместе.
        return db.withTransaction {
            val balanceTargets = mutableSetOf<BalanceRefresh>()
            var historyAmlQueued = false
            check(position(address) == after)

            for (event in page.transfers) {
                val operation = ConfirmedOperation(
                    txId = event.txId,
                    eventKey = event.eventKey,
                    sender = event.sender,
                    recipient = event.recipient,
                    token = event.token,
                    amount = event.amount.toBigInteger(),
                    timestamp = event.timestamp,
                )
                val eligibleWallet = historyAmlWalletId?.takeIf { event.externalDeposit }?.takeIf {
                    val enabledSince = autoAmlSince() ?: return@takeIf false
                    val now = System.currentTimeMillis()
                    val floor = maxOf(enabledSince, now - 24.hours.inWholeMilliseconds)
                    event.timestamp in floor..now
                }
                val saved = checkNotNull(transfers.save(operation, historyAmlWalletId = eligibleWallet))
                balanceTargets.addAll(saved.balanceTargets)
                historyAmlQueued = historyAmlQueued || saved.historyAmlQueued
            }

            sync.enqueue(balanceTargets.toList())
            dao.saveHistoryPosition(HistoryCursor(address, page.transfers.last().id))

            historyAmlQueued
        }
    }
}
