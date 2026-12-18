package com.profpay.data.market

import com.profpay.core.database.dao.wallet.ExchangeRatesDao
import com.profpay.data.market.repository.local.ExchangeRatesLocalRepositoryImpl
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineExchangeRateTest {
    @Test
    fun missingQuoteIsUnavailableAndCachedQuoteIsReadWithoutWriting() = runTest {
        val dao = mockk<ExchangeRatesDao>()
        val repository = ExchangeRatesLocalRepositoryImpl(dao)
        coEvery { dao.doesSymbolExist("TRXUSDT") } returns false

        assertEquals(0.0, repository.getRate("TRXUSDT"), 0.0)
        coVerify(exactly = 0) { dao.getExchangeRateValue(any()) }

        coEvery { dao.doesSymbolExist("TRXUSDT") } returns true
        coEvery { dao.getExchangeRateValue("TRXUSDT") } returns 0.28
        assertEquals(0.28, repository.getRate("TRXUSDT"), 0.0)
        coVerify(exactly = 0) { dao.updateExchangeRate(any(), any()) }
    }
}
