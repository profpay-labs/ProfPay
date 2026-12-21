package com.profpay.domain.transfer.usecase

import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.RecipientStatus
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import java.math.BigInteger

interface WalletTransfers {
    fun isValidRecipientAddress(address: String): Boolean

    suspend fun isAddressActivated(address: String): Boolean

    suspend fun checkRecipient(sender: WalletAddressLocal?, receiver: String, token: TokenType): RecipientStatus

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
        authorization: TransferAuthorization,
    ): TransferUiResult

    suspend fun acknowledgeConfirmation(requestId: String)
}
