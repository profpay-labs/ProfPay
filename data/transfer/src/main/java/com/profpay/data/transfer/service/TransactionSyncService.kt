package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.tron.Tron
import com.profpay.core.tron.model.TrxTransactionData
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TokenLocalRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Резервный источник подтверждённой истории для случая недоступности Wallet API. */
@Singleton
class TransactionSyncService @Inject internal constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val tokenLocalRepository: TokenLocalRepository,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    private val transfers: ConfirmedTransferStore,
    private val tron: Tron,
) {
    suspend fun startSync(walletId: Long) {
        val addresses = addressLocalRepository.getSotsWithTokensByBlockchain(BLOCKCHAIN_TRON, walletId)
        val reserve = centralAddressLocalRepository.observeSummary().first()?.address

        for (entry in addresses) {
            val address = entry.address.address
            syncUsdtTransactions(address)
            delay(SYNC_DELAY_MS.milliseconds)

            syncTrxTransactions(address)
            delay(SYNC_DELAY_MS.milliseconds)
        }

        reserve?.let { syncTrxTransactions(it) }
    }

    private suspend fun syncUsdtTransactions(address: String) = readHistory {
        val rows = tron.http.getTrc20Transactions(address, USDT_CONTRACT_ADDRESS, TRANSACTION_LIMIT).getOrThrow()

        for (row in rows) {
            if (!row.isUsdtTransfer()) continue

            val operation = ConfirmedOperation(
                txId = row.transactionId,
                eventKey = "",
                sender = row.from,
                recipient = row.to,
                token = "USDT",
                amount = row.value.toBigInteger(),
                timestamp = row.blockTimestamp,
            )
            saveIfRelated(address, operation)
        }
    }

    private suspend fun syncTrxTransactions(address: String) = readHistory {
        val rows = tron.http.getTrxTransactions(address, TRANSACTION_LIMIT).getOrThrow()

        for (row in rows) {
            val operation = row.confirmedOperation() ?: continue
            saveIfRelated(address, operation)
        }
    }

    private fun TrxTransactionData.confirmedOperation(): ConfirmedOperation? {
        val contract = rawData?.contract?.singleOrNull() ?: return null
        if (contract.type != "TransferContract" || ret.singleOrNull()?.contractRet != "SUCCESS") return null

        val value = contract.parameter?.value ?: return null
        if (value.ownerAddress.isBlank() || value.toAddress.isBlank() || value.amount <= 0) return null

        return ConfirmedOperation(
            txId = txId,
            eventKey = "trx",
            sender = tron.addressUtilities.hexToBase58CheckAddress(value.ownerAddress),
            recipient = tron.addressUtilities.hexToBase58CheckAddress(value.toAddress),
            token = "TRX",
            amount = value.amount.toBigInteger(),
            timestamp = blockTimestamp,
        )
    }

    private suspend fun saveIfRelated(address: String, operation: ConfirmedOperation) {
        if (address != operation.sender && address != operation.recipient) return
        if (operation.txId.isBlank() || operation.timestamp <= 0) return

        val saved = checkNotNull(transfers.save(operation))
        if (!saved.changed) return

        saved.sender?.let { updateBalance(it, operation.token) }
        saved.recipient?.takeIf { it.address != saved.sender?.address }?.let { updateBalance(it, operation.token) }
    }

    private suspend fun updateBalance(address: AddressEntity, token: String) {
        val id = checkNotNull(address.addressId)
        val balance = if (token == "TRX") {
            tron.addressUtilities.getTrxBalance(address.address)
        } else {
            tron.addressUtilities.getUsdtBalance(address.address)
        }
        tokenLocalRepository.updateBalance(id, token, balance)
    }

    private suspend fun readHistory(read: suspend () -> Unit) {
        try {
            read()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("TransactionSync", "Не удалось сверить историю (${error.javaClass.simpleName})")
        }
    }

    private companion object {
        const val BLOCKCHAIN_TRON = "Tron"
        const val TRANSACTION_LIMIT = 200
        const val SYNC_DELAY_MS = 3_000L
    }
}
