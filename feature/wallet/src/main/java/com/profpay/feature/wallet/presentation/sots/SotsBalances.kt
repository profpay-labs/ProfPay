package com.profpay.feature.wallet.presentation.sots

import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.presentation.components.sot.isMainSot
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import java.math.BigInteger

internal data class SotBalance(
    val address: WalletAddressLocal,
    val amount: String,
) {
    val index get() = address.sotIndex.toInt()
    val isMain get() = address.isMainSot
}

internal class WalletSotsBalance(addresses: List<AddressWithTokensLocal>, token: TokenType) {
    val cells: List<SotBalance>
    val total: String

    init {
        var sum = BigInteger.ZERO
        val unit = if (token == TokenType.USDT) "$" else token.tokenName

        // Нумерацию задаёт слот, а не позиция записи. При замене слот временно пустует.
        cells = addresses.filter { it.address.sotIndex.toInt() in 0..6 }
            .sortedBy { it.address.sotIndex }
            .map { entry ->
                val available = entry.tokens.firstOrNull { it.tokenName == token.tokenName }
                    ?.availableBalance ?: BigInteger.ZERO
                sum += available
                SotBalance(entry.address, "${available.toTokenAmount().tokenAmount()} $unit")
            }

        total = "${sum.toTokenAmount().feeAmount()} ${token.tokenName}"
    }
}
