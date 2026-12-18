package com.profpay.wallet.presentation.ui.shared.utils

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class WalletAmountsTest {
    @Test
    fun transferShortcutsRoundDownToWholeSun() {
        val balance = BigDecimal("2.000003")

        assertEquals("0.5", balance.transferShare(25).toPlainString())
        assertEquals("1.000001", balance.transferShare(50).toPlainString())
        assertEquals("1.500002", balance.transferShare(75).toPlainString())
        assertEquals(balance, balance.transferShare(100))
    }

    @Test
    fun transferShortcutsNeverRoundUpDustOrLoseLargeBalances() {
        val dust = BigDecimal("0.000001")
        val large = BigDecimal("123456789012345678.123456")

        assertEquals(BigDecimal.ZERO, dust.transferShare(75))
        assertEquals(dust, dust.transferShare(100))
        assertEquals(BigDecimal.ZERO, BigDecimal.ZERO.transferShare(100))
        assertEquals(BigDecimal.ZERO, BigDecimal("-0.01").transferShare(50))
        assertEquals(large, large.transferShare(100))
        assertEquals(BigDecimal("30864197253086419.530864"), large.transferShare(25))
    }

    @Test
    fun keepsSmallestUnitAndDoesNotShowTinyBalancesAsZero() {
        val amount = BigDecimal("0.000001")

        assertEquals("0,000001", amount.tokenAmount())
        assertEquals("0,000001", amount.feeAmount())
        assertEquals("<0,01 $", amount.dollars())
        assertEquals("0,00 $", BigDecimal.ZERO.dollars())
    }

    @Test
    fun distinguishesMissingPriceFromZeroBalance() {
        assertNull(BigDecimal.TEN.asDollars("TRX", BigDecimal.ZERO))
        assertNull(BigDecimal.TEN.asDollars("unknown", BigDecimal.ONE))
        assertEquals("22,40 $", BigDecimal(80).asDollars("TRX", BigDecimal("0.28")))
        assertEquals("10,00 $", BigDecimal.TEN.asDollars("USDT", BigDecimal.ZERO))
    }

    @Test
    fun formatsDisplayValuesWithoutLosingTokenPrecision() {
        assertEquals("1\u00a0158,123456", BigDecimal("1158.123456").tokenAmount())
        assertEquals("2,40", BigDecimal("2.4").feeAmount())
        assertEquals("-0,04%", (-0.04).percentChange())
    }
}
