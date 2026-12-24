package com.profpay.domain.transfer.usecase

import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.repository.BalanceChecker
import com.profpay.domain.wallet.model.TokenType
import java.math.BigDecimal
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateTransferUseCaseTest {
    private val params = ValidateTransferUseCase.Params(
        senderAddress = "fixture-sender",
        commissionAddress = "fixture-reserve",
        tokenType = TokenType.TRX,
        tokenBalance = BigDecimal("12"),
        amount = BigDecimal("10"),
        commission = BigDecimal("2"),
    )

    @Test
    fun trxTransferCannotSendZeroAfterActivationAndCommission() = runBlocking {
        val balances = object : BalanceChecker {
            override suspend fun isAddressActivated(address: String): Boolean = error("No RPC before validation")
            override suspend fun getTrxBalance(address: String): BigDecimal = error("No RPC before validation")
        }

        val result = ValidateTransferUseCase(balances).validate(params.copy(activationFee = BigDecimal("8")))

        assertTrue(result.exceptionOrNull() is TransferError.ValidationError)
    }

    @Test
    fun rejectsFractionalSunAndAmountsOutsideTheAssetRangeBeforeRpc() = runBlocking {
        val balances = object : BalanceChecker {
            override suspend fun isAddressActivated(address: String): Boolean = error("No RPC before validation")
            override suspend fun getTrxBalance(address: String): BigDecimal = error("No RPC before validation")
        }
        val validate = ValidateTransferUseCase(balances)
        val invalid = listOf(
            params.copy(amount = BigDecimal("10.0000001")),
            params.copy(amount = BigDecimal("9223372036854.775808")),
            params.copy(activationFee = BigDecimal("-0.000001")),
            params.copy(commission = BigDecimal("2.0000001")),
        )

        for (request in invalid) {
            assertTrue(validate.validate(request).exceptionOrNull() is TransferError)
        }
    }

    @Test
    fun acceptsTheLargestNativeAmountWithTheSameExactSunBalance() = runBlocking {
        val limit = BigDecimal("9223372036854.775807")
        val balances = object : BalanceChecker {
            override suspend fun isAddressActivated(address: String): Boolean = true
            override suspend fun getTrxBalance(address: String): BigDecimal = limit
        }

        val result = ValidateTransferUseCase(balances).validate(params.copy(amount = limit, tokenBalance = limit))

        assertTrue(result.isSuccess)
    }

    @Test
    fun usdtTransferChecksSeparateTrxPayerWithoutSubtractingTheFeeFromUsdt() = runBlocking {
        var checked = ""
        val balances = object : BalanceChecker {
            override suspend fun isAddressActivated(address: String): Boolean = address == params.senderAddress
            override suspend fun getTrxBalance(address: String): BigDecimal {
                checked = address
                return params.commission
            }
        }

        val result = ValidateTransferUseCase(balances).validate(
            params.copy(tokenType = TokenType.USDT, amount = params.tokenBalance),
        )

        assertTrue(result.isSuccess)
        assertEquals(params.commissionAddress, checked)
    }
}
