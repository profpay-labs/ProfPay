package com.profpay.domain.transfer.usecase

import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import java.math.BigInteger

interface WalletTransfers {
    suspend fun estimateCommission(
        sender: WalletAddressLocal,
        receiver: String,
        tokenName: String,
        amount: BigInteger,
    ): EstimateCommissionResult

    suspend fun commissionPayer(sender: WalletAddressLocal, tokenName: String): String

    suspend fun activationFee(receiver: String): BigInteger

    suspend fun sendTransaction(
        sender: String,
        receiver: String,
        amount: BigInteger,
        commission: BigInteger,
        tokenEntity: TokenBalanceLocal?,
        commissionResult: EstimateCommissionResult,
        expectedReceived: BigInteger,
        sourceTransactionId: Long? = null,
        expectedPayer: String? = null,
    ): TransferUiResult

    suspend fun acknowledgeConfirmation(requestId: String)
}
