package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.percentChange
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import java.math.BigDecimal

@Composable
internal fun WalletAssets(
    tokens: List<TokenLocal>,
    changes: Map<String, Double>,
    rate: BigDecimal,
    hidden: Boolean,
    onTokenClick: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth.value / LocalDensity.current.fontScale < 286f

        Column(Modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surface)) {
            tokens.forEachIndexed { index, token ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp))

                Box(Modifier.fillMaxWidth().clickable { onTokenClick(token.tokenName) }) {
                    Asset(token, changes[token.tokenName], rate, hidden, compact)
                }
            }
        }
    }
}

@Composable
private fun Asset(token: TokenLocal, change: Double?, rate: BigDecimal, hidden: Boolean, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val symbol = token.tokenName
    val logo = TokenName.entries.firstOrNull { it.tokenName == symbol }?.paintIconId
    val balance = token.balance.toTokenAmount()
    val quantity = if (hidden) "•••• $symbol" else "${balance.tokenAmount()} $symbol"
    val amount = if (hidden) "••••" else balance.asDollars(symbol, rate) ?: "—"

    @Composable
    fun priceChange() {
        Text(
            text = change?.percentChange() ?: "—",
            color = when {
                change == null -> colors.onSurfaceVariant
                change < 0 -> colors.error
                else -> colors.greenColor
            },
            style = MaterialTheme.typography.labelMedium,
        )
    }

    if (compact) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (logo != null) Image(painterResource(logo), null, Modifier.size(29.dp))
                Text(symbol, Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.bodySmall)
                priceChange()
            }
            Spacer(Modifier.height(18.dp))
            BasicText(
                text = amount,
                style = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
                autoSize = PreferSingleLine(maxFontSize = 20.sp, minFontSize = 14.sp),
            )
            Text(quantity, Modifier.padding(top = 5.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = if (compactScreenHeight) 8.dp else 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (logo != null) Image(painterResource(logo), null, Modifier.size(42.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(symbol, style = MaterialTheme.typography.bodyLarge)
                Text(quantity, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(
                    text = amount,
                    style = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface, textAlign = TextAlign.End),
                    autoSize = PreferSingleLine(maxFontSize = 16.sp),
                )
                priceChange()
            }
        }
    }
}
