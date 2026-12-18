package com.profpay.wallet.presentation.ui.feature.wallet.walletSots

import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import java.math.BigInteger

internal val WalletAddressLocal.isMainSot: Boolean
    get() = isGeneralAddress || sotIndex.toInt() == 0 || sotDerivationIndex == 0

internal val WalletAddressLocal.sotTitle: String
    get() = when {
        sotIndex.toInt() !in 0..6 -> "Архивная сота"
        isMainSot -> "Главная сота"
        else -> "Сота ${sotIndex + 1}"
    }

internal data class SotBalance(
    val address: WalletAddressLocal,
    val amount: String,
) {
    val index get() = address.sotIndex.toInt()
    val isMain get() = address.isMainSot
    val title get() = address.sotTitle
}

internal class WalletSotsBalance(addresses: List<AddressWithTokensLocal>, token: TokenName) {
    val cells: List<SotBalance>
    val total: String

    init {
        var sum = BigInteger.ZERO
        val unit = if (token == TokenName.USDT) "$" else token.tokenName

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
