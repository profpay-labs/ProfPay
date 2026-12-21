package com.profpay.domain.transfer.usecase

import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.TransferCosts
import com.profpay.domain.transfer.repository.BalanceChecker
import com.profpay.domain.wallet.model.TokenType
import java.math.BigDecimal
import javax.inject.Inject

class ValidateTransferUseCase @Inject constructor(
    private val balanceChecker: BalanceChecker,
) {
    suspend fun validate(params: Params): Result<Unit> {
        val commission = params.commission
        if (commission.signum() <= 0) return Result.failure(TransferError.InvalidCommission)

        val costs = TransferCosts(params.tokenType, params.amount, commission, params.activationFee)
        if (params.amount.signum() <= 0 || costs.receivedAmount.signum() <= 0) {
            return Result.failure(TransferError.ValidationError("amount", "После вычета комиссии сумма должна быть больше нуля"))
        }
        if (!balanceChecker.isAddressActivated(params.senderAddress)) {
            return Result.failure(TransferError.AddressNotActivated)
        }

        val feeBalance = balanceChecker.getTrxBalance(params.commissionAddress)
        if (feeBalance < commission) {
            return Result.failure(
                TransferError.InsufficientFeeBalance(
                    feeAddress = params.commissionAddress,
                    required = commission.toPlainString(),
                    available = feeBalance.toPlainString(),
                ),
            )
        }

        val balance = if (params.tokenType == TokenType.TRX) {
            minOf(feeBalance, params.tokenBalance)
        } else {
            params.tokenBalance
        }
        if (balance < params.amount) {
            return Result.failure(
                TransferError.AmountExceedsBalance(
                    requested = params.amount.toPlainString(),
                    available = balance.toPlainString(),
                ),
            )
        }

        return Result.success(Unit)
    }

    data class Params(
        val senderAddress: String,
        val commissionAddress: String,
        val tokenType: TokenType,
        val tokenBalance: BigDecimal,
        val amount: BigDecimal,
        val commission: BigDecimal,
        val activationFee: BigDecimal = BigDecimal.ZERO,
    )
}
