package com.profpay.domain.transfer.usecase

import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import java.math.BigInteger
import javax.inject.Inject

class MoveReceiptToMainAddress @Inject constructor(
    private val addresses: AddressLocalRepository,
    private val transfers: WalletTransfers,
) {
    class Review internal constructor(
        val receiptId: Long,
        val sender: String,
        val recipient: String,
        val payer: String,
        val token: TokenBalanceLocal,
        val amount: BigInteger,
        val quote: EstimateCommissionResult,
        val activationFee: BigInteger?,
        val authorization: TransferAuthorization,
    ) {
        val commission = receiptCommission(quote)
        val received = commission?.let { receiptAmountToReceive(amount, token.tokenName, it, activationFee) }
    }

    suspend fun prepare(
        address: AddressWithTokensLocal,
        amount: BigInteger,
        tokenName: String,
        receiptId: Long,
        authorization: TransferAuthorization,
    ): Review {
        val sender = address.address
        if (authorization.walletId != sender.walletId || !authorization.isCurrent()) {
            throw TransferError.ConfirmationExpired
        }

        val token = address.tokens.firstOrNull { it.tokenName == tokenName } ?: throw TransferError.TokenNotFound
        val recipient = addresses.getGeneralAddressByWalletId(sender.walletId)
        val payer = transfers.commissionPayer(sender, tokenName)
        val quote = transfers.estimateCommission(sender, recipient, tokenName, amount)
        val activation = if (tokenName == "TRX") transfers.activationFee(recipient) else BigInteger.ZERO

        return Review(
            receiptId, sender.address, recipient, payer, token, amount, quote,
            activation.takeIf { it.signum() > 0 }, authorization,
        )
    }

    suspend fun confirm(review: Review): TransferUiResult {
        if (!review.authorization.isCurrent()) return TransferUiResult.Failure(TransferError.ConfirmationExpired)

        val commission = checkNotNull(review.commission)
        val received = checkNotNull(review.received)
        check(received.signum() > 0)

        return transfers.sendTransaction(
            sender = review.sender,
            receiver = review.recipient,
            amount = review.amount,
            commission = commission,
            tokenEntity = review.token,
            commissionResult = review.quote,
            expectedReceived = received,
            sourceTransactionId = review.receiptId,
            expectedPayer = review.payer,
            authorization = review.authorization,
        )
    }

    suspend fun acknowledge(requestId: String) = transfers.acknowledgeConfirmation(requestId)
}

fun receiptCommission(estimate: EstimateCommissionResult): BigInteger? =
    estimate.commission.toBigIntegerOrNull()?.takeIf { it.signum() > 0 }

fun receiptAmountToReceive(
    amount: BigInteger,
    tokenName: String,
    commission: BigInteger,
    activationFee: BigInteger?,
): BigInteger = if (tokenName == "TRX") {
    amount - commission - (activationFee ?: BigInteger.ZERO)
} else {
    amount
}
