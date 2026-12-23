package com.profpay.wallet.presentation.ui.shared.utils

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val ru = Locale.forLanguageTag("ru-RU")

private fun BigDecimal.formatted(pattern: String): String =
    DecimalFormat(pattern, DecimalFormatSymbols.getInstance(ru)).format(this)

fun BigDecimal.tokenAmount(): String = formatted("#,##0.######")

fun BigDecimal.feeAmount(): String = formatted("#,##0.00####")

fun BigDecimal.dollars(): String =
    if (signum() > 0 && this < BigDecimal("0.01")) "<0,01 $" else formatted("#,##0.00") + " $"

fun BigDecimal.asDollars(token: String, trxRate: BigDecimal): String? = when (token) {
    "TRX" -> if (trxRate.signum() > 0) multiply(trxRate).dollars() else null
    "USDT" -> dollars()
    else -> null
}

fun Double.percentChange(): String =
    if (isFinite()) toBigDecimal().formatted("+0.00;-0.00") + "%" else "—"
