package com.profpay.feature.transfer.presentation.model

import com.profpay.core.common.converter.toSunAmount
import com.profpay.core.common.converter.toTokenAmount
import java.math.BigDecimal

internal fun BigDecimal.transferShare(percent: Int): BigDecimal {
    require(percent in 1..100)

    // Делим в целых SUN, чтобы доля баланса не округлялась вверх.
    val units = max(BigDecimal.ZERO).toSunAmount()
    return (units * percent.toBigInteger() / 100.toBigInteger()).toTokenAmount()
}
