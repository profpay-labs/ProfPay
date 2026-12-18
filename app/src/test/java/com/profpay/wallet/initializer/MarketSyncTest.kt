package com.profpay.wallet.initializer

import android.util.Log
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.model.ExchangeRate
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.market.repository.MarketRepository
import com.profpay.domain.market.repository.TradingInsightsLocalRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException
import java.math.BigDecimal

class MarketSyncTest {
    @Test
    fun failuresAndZeroPricesKeepCachedQuotesUntilSuccessfulRefresh() = runTest {
        val rates = mockk<ExchangeRatesLocalRepository>(relaxUnitFun = true)
        val trends = mockk<TradingInsightsLocalRepository>()
        val remote = mockk<MarketRepository>()
        val market = MarketSync(rates, trends, remote, StandardTestDispatcher(testScheduler))

        coEvery { remote.getExchangeRate(any()) } returns Result.failure(IOException())
        coEvery { remote.getPriceChange24h(any()) } returns Result.failure(IOException())
        coEvery { rates.exists("TRXUSDT") } returns true
        coEvery { remote.getExchangeRate(BinanceSymbol.TRX_USDT) } returnsMany listOf(
            Result.success(ExchangeRate("TRXUSDT", BigDecimal.ZERO, 1)),
            Result.success(ExchangeRate("TRXUSDT", BigDecimal("0.28"), 2)),
        )

        mockkStatic(Log::class)
        try {
            every { Log.w(any(), any<String>()) } returns 0

            market.refresh()
            assertEquals(0L, market.revision.value)
            coVerify(exactly = 0) { rates.update(any(), any()) }
            coVerify(exactly = 0) { trends.updatePriceChange24h(any(), any()) }

            market.refresh()
            assertEquals(1L, market.revision.value)
            coVerify(exactly = 1) { rates.update("TRXUSDT", 0.28) }
            coVerify(exactly = 0) { rates.insert(any()) }
            coVerify(exactly = 0) { trends.insert(any()) }
        } finally {
            unmockkStatic(Log::class)
        }
    }
}
