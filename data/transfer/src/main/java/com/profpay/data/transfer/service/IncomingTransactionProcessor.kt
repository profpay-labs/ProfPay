package com.profpay.data.transfer.service

import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.tron.Tron
import com.profpay.data.transfer.service.ConfirmedTransferStore.PushReceipt
import com.profpay.domain.transfer.usecase.ActivateSots
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TokenLocalRepository
import java.math.BigInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IncomingTransactionProcessor @Inject internal constructor(
    private val transfers: ConfirmedTransferStore,
    private val tokenLocalRepository: TokenLocalRepository,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    private val activation: ActivateSots,
    private val tron: Tron,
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

    /** Сохраняет проверенное поступление. Задание авто-AML создаётся в той же транзакции Room. */
    suspend fun processNewTransaction(
        txid: String,
        targetAddress: String,
        from: String,
        to: String,
        amountStr: String,
        tokenSymbol: String,
        tokenType: TransactionToken,
        blockTimestamp: Long,
        autoCheckAml: Boolean,
        eventKey: String,
    ): ProcessResult {
        val amount = amountStr.toBigInteger()
        val operation = ConfirmedOperation(txid, eventKey, from, to, tokenSymbol, amount, blockTimestamp)
        val saved = transfers.save(operation, PushReceipt.Wallet(targetAddress, autoCheckAml))
        if (saved?.pushClaimed != true) return ProcessResult.Skipped

        saved.sender?.let { updateBalance(it, tokenType) }
        saved.recipient?.takeIf { it.address != saved.sender?.address }?.let { updateBalance(it, tokenType) }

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
        val saved = transfers.save(operation, PushReceipt.Reserve)
        if (saved?.pushClaimed != true) return CentralAddressResult.Skipped

        val reserve = checkNotNull(saved.reserveAddress)
        val balance = tron.addressUtilities.getTrxBalance(reserve)
        centralAddressLocalRepository.updateTrxBalance(balance)

        if (reserve != to) return CentralAddressResult.Processed

        if (activateAddresses) activation.activate()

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

    private suspend fun updateBalance(address: AddressEntity, token: TransactionToken) {
        val id = checkNotNull(address.addressId)
        val balance = when (token) {
            TransactionToken.TRX -> tron.addressUtilities.getTrxBalance(address.address)
            TransactionToken.USDT -> tron.addressUtilities.getUsdtBalance(address.address)
        }
        tokenLocalRepository.updateBalance(id, token.symbol, balance)
    }
}

enum class TransactionToken(val symbol: String) {
    TRX("TRX"),
    USDT("USDT"),
}
