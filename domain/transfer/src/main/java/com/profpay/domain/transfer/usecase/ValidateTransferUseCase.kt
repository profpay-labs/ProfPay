package com.profpay.domain.transfer.usecase

import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.TransferCosts
import com.profpay.domain.transfer.repository.BalanceChecker
import com.profpay.domain.wallet.model.TokenType
import java.math.BigDecimal
import java.math.BigInteger
import javax.inject.Inject

class ValidateTransferUseCase @Inject constructor(
    private val balanceChecker: BalanceChecker,
) {
    fun validateAmounts(token: TokenType, amount: BigDecimal, commission: BigDecimal? = null): Result<Unit> {
        if (commission != null &&
            (commission.signum() <= 0 || !commission.isExactTokenAmount() || commission > MAX_TRX)
        ) {
            return Result.failure(TransferError.InvalidCommission)
        }

        val limit = if (token == TokenType.TRX) MAX_TRX else MAX_USDT
        if (!amount.isExactTokenAmount() || amount > limit) {
            return Result.failure(TransferError.ValidationError("amount", "Сумма выходит за допустимые пределы актива"))
        }
        if (amount.signum() <= 0) {
            return Result.failure(TransferError.ValidationError("amount", "Сумма должна быть больше нуля"))
        }

        return Result.success(Unit)
    }

    suspend fun validate(params: Params): Result<Unit> {
        val commission = params.commission
        val amounts = validateAmounts(params.tokenType, params.amount, commission)
        if (amounts.isFailure) return amounts

        val activation = params.activationFee
        if (activation.signum() < 0 || !activation.isExactTokenAmount() || activation > MAX_TRX) {
            return Result.failure(TransferError.ValidationError("activationFee", "Некорректная стоимость активации"))
        }

        val costs = TransferCosts(params.tokenType, params.amount, commission, params.activationFee)
        if (costs.receivedAmount.signum() <= 0) {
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

    private fun BigDecimal.isExactTokenAmount(): Boolean = stripTrailingZeros().scale() <= TOKEN_DECIMALS

    private companion object {
        const val TOKEN_DECIMALS = 6
        val MAX_TRX = BigDecimal.valueOf(Long.MAX_VALUE, TOKEN_DECIMALS)
        val MAX_USDT = BigDecimal(BigInteger.ONE.shiftLeft(256) - BigInteger.ONE, TOKEN_DECIMALS)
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
