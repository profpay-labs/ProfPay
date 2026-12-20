package com.profpay.wallet.presentation.viewmodel.wallet

import com.profpay.domain.wallet.model.local.TokenLocal
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

internal data class WalletPortfolio(
    val walletName: String = "",
    val tokens: List<TokenLocal> = emptyList(),
    val rate: BigDecimal = BigDecimal.ZERO,
    val changes: Map<String, Double> = emptyMap(),
    val totalBalance: BigInteger = BigInteger.ZERO,
    val hasValuation: Boolean = true,
    val change24h: Double? = null,
)

internal fun valuePortfolio(
    walletName: String,
    tokens: List<TokenLocal>,
    rate: BigDecimal,
    changes: Map<String, Double>,
): WalletPortfolio {
    // Веса обоих активов выражены в минимальных единицах USDT.
    val positions = tokens.map { token ->
        val amount = token.balance.toBigDecimal()
        token to if (token.tokenName == "TRX") amount.multiply(rate) else amount
    }

    val total = positions.sumOf { it.second }
    val hasValuation = rate.signum() > 0 || tokens.none { it.tokenName == "TRX" && it.balance.signum() > 0 }
    val hasChanges = tokens.isNotEmpty() && tokens.all { it.balance.signum() == 0 || it.tokenName in changes }
    val percentage = when {
        !hasValuation || !hasChanges -> null
        total.signum() == 0 -> 0.0
        else -> {
            val weighted = positions.sumOf { (token, value) ->
                value.multiply(changes.getOrDefault(token.tokenName, 0.0).toBigDecimal())
            }

            weighted.divide(total, 8, RoundingMode.HALF_UP).toDouble().coerceIn(-100.0, 100.0)
        }
    }

    return WalletPortfolio(
        walletName = walletName,
        tokens = tokens,
        rate = rate,
        changes = changes,
        totalBalance = total.toBigInteger(),
        hasValuation = hasValuation,
        change24h = percentage,
    )
}
