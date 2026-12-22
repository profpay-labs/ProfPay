package com.profpay.data.transfer.service

import com.profpay.data.transfer.service.ConfirmedTransferStore.PushReceipt
import com.profpay.domain.transfer.usecase.ActivateSots
import java.math.BigInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IncomingTransactionProcessor @Inject internal constructor(
    private val transfers: ConfirmedTransferStore,
    private val activation: ActivateSots,
) {
    sealed class ProcessResult {
        data class Sent(val amount: BigInteger, val tokenSymbol: String, val toAddress: String) : ProcessResult()

        data class Received(
            val amount: BigInteger,
            val tokenSymbol: String,
            val fromAddress: String,
            val toAddress: String,
            val txid: String,
        ) : ProcessResult()

        data object Skipped : ProcessResult()
    }

    /** Сохраняет проверенное поступление и задания обновления балансов и авто-AML. */
    suspend fun processNewTransaction(
        txid: String,
        targetAddress: String,
        from: String,
        to: String,
        amountStr: String,
        tokenSymbol: String,
        blockTimestamp: Long,
        autoCheckAml: Boolean,
        eventKey: String,
    ): ProcessResult {
        val amount = amountStr.toBigInteger()
        val operation = ConfirmedOperation(txid, eventKey, from, to, tokenSymbol, amount, blockTimestamp)
        val saved = transfers.save(operation, PushReceipt.Wallet(targetAddress, autoCheckAml))
        if (saved?.pushClaimed != true) return ProcessResult.Skipped

        return if (targetAddress == from) {
            ProcessResult.Sent(amount, tokenSymbol, to)
        } else {
            ProcessResult.Received(amount, tokenSymbol, from, to, txid)
        }
    }

    suspend fun processCentralAddressTransaction(
        txid: String,
        from: String,
        to: String,
        amountStr: String,
        tokenSymbol: String,
        blockTimestamp: Long,
        eventKey: String,
        activateAddresses: Boolean,
    ): CentralAddressResult {
        val amount = amountStr.toBigInteger()
        val operation = ConfirmedOperation(txid, eventKey, from, to, tokenSymbol, amount, blockTimestamp)
        val saved = transfers.save(operation, PushReceipt.Reserve(activateAddresses))
        if (saved?.pushClaimed != true) return CentralAddressResult.Skipped

        val reserve = checkNotNull(saved.reserveAddress)

        if (reserve != to) return CentralAddressResult.Processed

        if (activateAddresses) activation.resume()

        return CentralAddressResult.Deposited(amount, tokenSymbol, from)
    }

    sealed class CentralAddressResult {
        data class Deposited(
            val amount: BigInteger,
            val tokenSymbol: String,
            val fromAddress: String,
        ) : CentralAddressResult()

        data object Processed : CentralAddressResult()

        data object Skipped : CentralAddressResult()
    }
}
