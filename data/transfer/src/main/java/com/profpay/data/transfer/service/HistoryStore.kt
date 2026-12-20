package com.profpay.data.transfer.service

import androidx.room.withTransaction
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.HistoryCursor
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.WalletSync
import com.profpay.core.tron.model.InternalTransferKey
import com.profpay.data.transfer.api.ConfirmedTransfer
import com.profpay.data.transfer.api.HistoryPage
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import java.math.BigInteger
import javax.inject.Inject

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
    private val db: AppDatabase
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
            sync.central()?.let { add(BalanceRefresh(owner, it, "TRX")) }
        }
        sync.enqueue(targets)
    }

    suspend fun finish(owner: String, successful: Boolean) = db.withTransaction {
        val complete = successful && sync.pending(owner).isEmpty()
        val timestamp = if (complete) System.currentTimeMillis() else sync.lastSuccess(owner)
        sync.save(WalletSync(owner, timestamp, unavailable = !complete))
    }

    suspend fun position(address: String): Long = dao.historyPosition(address) ?: 0L

    suspend fun save(address: String, after: Long, page: HistoryPage, balanceOwner: String = address) {
        page.validate(address, after)
        if (page.transfers.isEmpty()) return

        val changed = mutableSetOf<BalanceRefresh>()
        // При отмене синхронизации и записи, и позиция страницы откатятся вместе.
        db.withTransaction {
            check(position(address) == after)

            val central = db.getCentralAddressDao().getCentralAddress()?.address
            val addresses = db.getAddressDao()

            for (event in page.transfers) {
                val sender = addresses.getAddressEntityByAddress(event.sender)
                val receiver = addresses.getAddressEntityByAddress(event.recipient)

                if (sender != null || central == event.sender) {
                    changed.add(BalanceRefresh(balanceOwner, event.sender, event.token))
                }

                if (receiver != null || central == event.recipient) {
                    changed.add(BalanceRefresh(balanceOwner, event.recipient, event.token))
                }

                val wallets = setOfNotNull(sender?.walletId, receiver?.walletId)
                for (walletId in wallets) {
                    val type = when {
                        sender != null && receiver != null -> TransactionType.BETWEEN_YOURSELF
                        sender != null -> TransactionType.SEND
                        else -> TransactionType.RECEIVE
                    }

                    dao.mergeConfirmed(event.row(walletId, sender?.addressId, receiver?.addressId, type))
                }

                if (central == event.sender || central == event.recipient) {
                    dao.mergeConfirmed(event.row(0, sender?.addressId, receiver?.addressId, TransactionType.CENTRAL_ADDRESS))
                }

                if (sender != null || central == event.sender) {
                    db.getPendingTransactionDao().deleteUntracked(event.txId)
                }
            }

            sync.enqueue(changed.toList())
            dao.saveHistoryPosition(HistoryCursor(address, page.transfers.last().id))
        }
    }

    private fun ConfirmedTransfer.row(wallet: Long, from: Long?, to: Long?, type: TransactionType) = TransactionEntity(
        txId = txId, eventKey = eventKey, walletId = wallet,
        senderAddressId = from, receiverAddressId = to,
        senderAddress = sender, receiverAddress = recipient,
        tokenName = token, amount = amount.toBigInteger(), timestamp = timestamp,
        status = "Success", statusCode = TransactionStatusCode.SUCCESS.code,
        type = type.code, commission = BigInteger.ZERO,
    )
}
