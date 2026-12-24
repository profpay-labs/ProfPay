package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.tron.Tron
import com.profpay.core.tron.model.TrxTransactionData
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/** Резервный источник подтверждённой истории для случая недоступности Wallet API. */
@Singleton
internal class TransactionSyncService @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val transfers: ConfirmedTransferStore,
    private val tron: Tron,
) {
    private enum class Asset { TRX, USDT }

    private data class Target(val address: String, val asset: Asset)

    fun forWallet(walletId: Long, clock: TimeSource = TimeSource.Monotonic) = Session(walletId, clock)

    inner class Session internal constructor(
        private val walletId: Long,
        private val clock: TimeSource,
    ) {
        private val nextAttempt = mutableMapOf<Target, TimeMark>()

        fun reset() = nextAttempt.clear()

        suspend fun refresh(
            walletUnavailable: Boolean,
            reserveAddress: String?,
            isCurrent: suspend () -> Boolean,
        ): Duration {
            if (!isCurrent()) return RETRY_DELAY

            val targets = syncTargets(walletUnavailable, reserveAddress)
            nextAttempt.keys.retainAll(targets)

            val due = targets.filter { nextAttempt[it]?.hasPassedNow() != false }
            for ((index, target) in due.withIndex()) {
                if (index > 0) delay(REQUEST_GAP)
                if (!isCurrent()) return RETRY_DELAY

                val successful = readHistory {
                    when (target.asset) {
                        Asset.USDT -> syncUsdtTransactions(target.address, isCurrent)
                        Asset.TRX -> syncTrxTransactions(target.address, isCurrent)
                    }
                }

                val pause = if (successful) REFRESH_INTERVAL else RETRY_DELAY
                nextAttempt[target] = clock.markNow() + pause
            }

            val next = nextAttempt.values.minOfOrNull { -it.elapsedNow() }

            return next?.coerceIn(REQUEST_GAP, RETRY_DELAY) ?: RETRY_DELAY
        }

        private suspend fun syncTargets(walletUnavailable: Boolean, reserveAddress: String?): Set<Target> {
            return buildSet {
                if (walletUnavailable) {
                    for (entry in addressLocalRepository.getSotsWithTokensByBlockchain(BLOCKCHAIN_TRON, walletId)) {
                        add(Target(entry.address.address, Asset.USDT))
                        add(Target(entry.address.address, Asset.TRX))
                    }
                }
                if (reserveAddress != null) add(Target(reserveAddress, Asset.TRX))
            }
        }
    }

    private suspend fun syncUsdtTransactions(address: String, isCurrent: suspend () -> Boolean): Boolean {
        val rows = tron.http.getTrc20Transactions(address, USDT_CONTRACT_ADDRESS, TRANSACTION_LIMIT).getOrThrow()
        if (!isCurrent()) return false

        for (row in rows) {
            if (!row.isUsdtTransfer()) continue
            val amount = row.value.toBigIntegerOrNull()?.takeIf { it.signum() > 0 } ?: continue

            val operation = ConfirmedOperation(
                txId = row.transactionId,
                eventKey = "",
                sender = row.from,
                recipient = row.to,
                token = "USDT",
                amount = amount,
                timestamp = row.blockTimestamp,
            )
            saveIfRelated(address, operation)
        }

        return true
    }

    private suspend fun syncTrxTransactions(address: String, isCurrent: suspend () -> Boolean): Boolean {
        val rows = tron.http.getTrxTransactions(address, TRANSACTION_LIMIT).getOrThrow()
        if (!isCurrent()) return false

        for (row in rows) {
            val operation = row.confirmedOperation() ?: continue

            saveIfRelated(address, operation)
        }

        return true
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
        currentCoroutineContext().ensureActive()
        if (address != operation.sender && address != operation.recipient) return
        if (operation.txId.isBlank() || operation.timestamp <= 0) return

        transfers.saveFromTron(operation)
    }

    private suspend fun readHistory(read: suspend () -> Boolean): Boolean {
        return try {
            read()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w("TransactionSync", "Не удалось сверить историю (${error.javaClass.simpleName})")
            false
        }
    }

    private companion object {
        const val BLOCKCHAIN_TRON = "Tron"
        const val TRANSACTION_LIMIT = 200
        val REQUEST_GAP = 3.seconds
        val RETRY_DELAY = 1.minutes
        val REFRESH_INTERVAL = 5.minutes
    }
}
