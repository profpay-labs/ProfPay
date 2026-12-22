package com.profpay.data.transfer.service

import androidx.room.withTransaction
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import java.math.BigInteger
import javax.inject.Inject

internal data class ConfirmedOperation(
    val txId: String,
    val eventKey: String,
    val sender: String,
    val recipient: String,
    val token: String,
    val amount: BigInteger,
    val timestamp: Long,
)

internal class ConfirmedTransferStore @Inject constructor(private val db: AppDatabase) {
    sealed interface PushReceipt {
        data class Wallet(val targetAddress: String, val autoCheckAml: Boolean) : PushReceipt

        data class Reserve(val activateAddresses: Boolean) : PushReceipt
    }

    data class Saved(
        val reserveAddress: String?,
        val pushClaimed: Boolean,
        val balanceTargets: Set<BalanceRefresh>,
        val historyAmlQueued: Boolean = false,
    )

    suspend fun save(
        operation: ConfirmedOperation,
        push: PushReceipt? = null,
        historyAmlWalletId: Long? = null,
    ): Saved? = db.withTransaction {
        val addresses = db.getAddressDao()
        val sender = addresses.getAddressEntityByAddress(operation.sender)
        val recipient = addresses.getAddressEntityByAddress(operation.recipient)
        val central = db.getWalletSyncDao().central()
        val reserveAddress = central?.takeIf {
            operation.token == "TRX" && (it == operation.sender || it == operation.recipient)
        }

        val claimWallet = when (push) {
            is PushReceipt.Wallet -> {
                val target = when (push.targetAddress) {
                    sender?.address -> sender
                    recipient?.address -> recipient
                    else -> null
                }
                target?.walletId ?: return@withTransaction null
            }
            is PushReceipt.Reserve -> if (reserveAddress != null) 0L else return@withTransaction null
            null -> null
        }
        val amlEligible = sender == null && operation.sender != central && recipient != null &&
            operation.isAmlEligible()
        val enqueuePushAml = push is PushReceipt.Wallet && push.autoCheckAml && amlEligible

        val dao = db.getTransactionsDao()
        val walletIds = setOfNotNull(sender?.walletId, recipient?.walletId, 0L.takeIf { reserveAddress != null })
        var claimed = false
        var changed = false
        var historyAmlQueued = false

        for (walletId in walletIds) {
            val type = when {
                walletId == 0L -> TransactionType.CENTRAL_ADDRESS
                sender != null && recipient != null -> TransactionType.BETWEEN_YOURSELF
                sender != null -> TransactionType.SEND
                else -> TransactionType.RECEIVE
            }
            val row = operation.toRow(walletId, sender?.addressId, recipient?.addressId, type)

            if (walletId == claimWallet) {
                claimed = dao.recordIncoming(row, enqueuePushAml)
            } else {
                changed = dao.mergeConfirmed(row) || changed
                if (walletId == historyAmlWalletId && type == TransactionType.RECEIVE && amlEligible) {
                    historyAmlQueued = dao.claimAutomaticAml(row, fromHistory = true)
                }
            }
        }

        if (sender != null || reserveAddress == operation.sender || push is PushReceipt.Reserve) {
            db.getPendingTransactionDao().deleteUntracked(operation.txId)
        }

        val balances = if (claimed || (push == null && changed)) {
            buildSet {
                for (address in listOfNotNull(sender, recipient)) {
                    val owner = addresses.findWalletRootAddress(address.walletId) ?: continue
                    add(BalanceRefresh(owner, address.address, operation.token))
                }

                // Системный TRX общий для всех кошельков, у задачи свой адрес владельца.
                if (reserveAddress != null) {
                    add(BalanceRefresh(reserveAddress, reserveAddress, "TRX"))
                }
            }
        } else {
            emptySet()
        }

        if (claimed) {
            db.getWalletSyncDao().enqueue(balances.toList())

            if (push is PushReceipt.Reserve && push.activateAddresses && reserveAddress == operation.recipient) {
                db.getAddressActivationDao().enqueueWalletCells(operation.recipient)
            }
        }

        Saved(reserveAddress, claimed, balances, historyAmlQueued)
    }

    suspend fun saveFromTron(operation: ConfirmedOperation) = db.withTransaction {
        val saved = checkNotNull(save(operation))
        if (saved.balanceTargets.isEmpty()) return@withTransaction

        db.getWalletSyncDao().enqueue(saved.balanceTargets.toList())
    }

    private fun ConfirmedOperation.isAmlEligible(): Boolean {
        val threshold = when (token) {
            "TRX" -> 5_000_000L
            "USDT" -> 1_000_000L
            else -> return false
        }

        return amount > BigInteger.valueOf(threshold)
    }

    private fun ConfirmedOperation.toRow(
        walletId: Long,
        senderId: Long?,
        recipientId: Long?,
        type: TransactionType,
    ) = TransactionEntity(
        txId = txId,
        eventKey = eventKey,
        senderAddressId = senderId,
        receiverAddressId = recipientId,
        senderAddress = sender,
        receiverAddress = recipient,
        walletId = walletId,
        tokenName = token,
        amount = amount,
        timestamp = timestamp,
        status = "Success",
        type = type.code,
        statusCode = TransactionStatusCode.SUCCESS.code,
    )
}
