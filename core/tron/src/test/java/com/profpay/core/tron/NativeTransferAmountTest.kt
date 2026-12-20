package com.profpay.core.tron

import com.profpay.core.tron.impl.toNativeTransferAmount
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class NativeTransferAmountTest {
    @Test
    fun acceptsPositiveAmountsThroughLongMaxValue() {
        assertEquals(1L, BigInteger.ONE.toNativeTransferAmount())
        assertEquals(Long.MAX_VALUE, BigInteger.valueOf(Long.MAX_VALUE).toNativeTransferAmount())
    }

    @Test
    fun rejectsZeroNegativeValuesAndAmountsThatWouldWrap() {
        val invalidAmounts = listOf(
            BigInteger.ZERO,
            BigInteger.ONE.negate(),
            BigInteger.valueOf(Long.MAX_VALUE) + BigInteger.ONE,
            BigInteger.ONE.shiftLeft(64) + BigInteger.ONE,
        )

        invalidAmounts.forEach { amount ->
            assertThrows(IllegalArgumentException::class.java) { amount.toNativeTransferAmount() }
        }
    }
}
