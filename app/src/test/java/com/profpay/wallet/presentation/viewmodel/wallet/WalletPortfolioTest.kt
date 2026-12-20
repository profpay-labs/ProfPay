package com.profpay.wallet.presentation.viewmodel.wallet

import com.profpay.domain.wallet.model.local.TokenLocal
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WalletPortfolioTest {
    @Test
    fun equalTrxAndUsdtPositionsHaveEqualWeights() {
        val portfolio = valuePortfolio(
            walletName = "Wallet 1",
            tokens = listOf(token("TRX", 400_000_000), token("USDT", 100_000_000)),
            rate = "0.25".toBigDecimal(),
            changes = mapOf("TRX" to 10.0, "USDT" to 0.0),
        )

        assertEquals(200_000_000L.toBigInteger(), portfolio.totalBalance)
        assertEquals(5.0, portfolio.change24h)
    }

    @Test
    fun usdtOnlyCanBeValuedWithoutATrxQuote() {
        val tokens = listOf(token("TRX", 0), token("USDT", 101))
        val portfolio = valuePortfolio("Wallet 1", tokens, 0.toBigDecimal(), mapOf("USDT" to -2.0))

        assertTrue(portfolio.hasValuation)
        assertEquals(101.toBigInteger(), portfolio.totalBalance)
        assertEquals(-2.0, portfolio.change24h)
    }

    @Test
    fun missingQuoteOrChangeDoesNotRenderAPartialPercentage() {
        val tokens = listOf(token("TRX", 40), token("USDT", 100))
        val withoutRate = valuePortfolio("Wallet 1", tokens, 0.toBigDecimal(), mapOf("USDT" to 1.0, "TRX" to 2.0))
        val withoutChange = valuePortfolio("Wallet 1", tokens, 1.toBigDecimal(), mapOf("USDT" to 1.0))

        assertFalse(withoutRate.hasValuation)
        assertNull(withoutRate.change24h)
        assertTrue(withoutChange.hasValuation)
        assertNull(withoutChange.change24h)
    }

    private fun token(name: String, balance: Long) =
        TokenLocal(addressId = 1, tokenName = name, balance = balance.toBigInteger())
}
