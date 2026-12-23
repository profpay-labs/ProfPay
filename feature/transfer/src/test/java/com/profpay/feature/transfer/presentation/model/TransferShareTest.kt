package com.profpay.feature.transfer.presentation.model

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class TransferShareTest {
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
}
