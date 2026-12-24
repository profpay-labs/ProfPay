package com.profpay.feature.home.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.feature.home.R
import com.profpay.wallet.presentation.ui.shared.utils.dollars
import com.profpay.wallet.presentation.ui.shared.utils.percentChange
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.math.BigInteger
import com.profpay.core.ui.R as UiR

@Composable
fun HomeBalance(
    syncStatus: WalletHistoryStatus,
    totalBalance: BigInteger,
    pricePercentage24h: Double?,
    onSend: () -> Unit,
    onSystemTrx: () -> Unit,
    hidden: Boolean = false,
    onToggleBalance: () -> Unit = {},
    hasValuation: Boolean = true,
    issue: ConnectionIssue? = null,
    offlineArtwork: @Composable (ConnectionIssue, Modifier) -> Unit = { _, _ -> },
    offlineStatus: @Composable (ConnectionIssue) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite
    val foreground = if (dark) colors.onBackground else Color.White
    val muted = if (dark) Color(0xFFC2CED1) else Color.White.copy(alpha = 0.92f)
    val compact = compactScreenHeight

    Column(Modifier.fillMaxWidth().padding(start = 21.dp, end = 21.dp, bottom = if (compact) 12.dp else 22.dp)) {
        BalanceHeader(
            totalBalance = totalBalance,
            hidden = hidden,
            hasValuation = hasValuation,
            issue = issue,
            foreground = foreground,
            muted = muted,
            onToggleBalance = onToggleBalance,
            offlineArtwork = offlineArtwork,
        )

        Column(
            modifier = Modifier.padding(top = if (compact) 4.dp else 8.dp, bottom = if (compact) 12.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AnimatedContent(
                targetState = issue,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "Состояние баланса",
            ) { problem ->
                if (problem != null) {
                    offlineStatus(problem)
                } else {
                    BalanceDailyChange(pricePercentage24h, dark, muted)
                }
            }

            WalletSyncStatus(status = syncStatus, textColor = muted)
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = this.maxWidth.value / LocalDensity.current.fontScale < 308f

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BalanceAction(
                    modifier = (if (stack) Modifier.fillMaxWidth() else Modifier.weight(0.92f))
                        .alpha(if (issue == null) 1f else .78f),
                    title = stringResource(R.string.home_send),
                    icon = UiR.drawable.pp_ui_send,
                    primary = issue == null,
                    onClick = onSend,
                )
                BalanceAction(
                    modifier = if (stack) Modifier.fillMaxWidth() else Modifier.weight(1f),
                    title = stringResource(R.string.home_system_trx),
                    icon = UiR.drawable.pp_ui_power,
                    primary = false,
                    onClick = onSystemTrx,
                )
            }
        }
    }
}

@Composable
private fun BalanceHeader(
    totalBalance: BigInteger,
    hidden: Boolean,
    hasValuation: Boolean,
    issue: ConnectionIssue?,
    foreground: Color,
    muted: Color,
    onToggleBalance: () -> Unit,
    offlineArtwork: @Composable (ConnectionIssue, Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val amount = when {
            hidden -> "••••••"
            !hasValuation -> "—"
            else -> totalBalance.toTokenAmount().dollars()
        }
        val showArt = issue != null && this.maxWidth >= 280.dp && amount.length <= 13 &&
            LocalDensity.current.fontScale <= 1.3f
        val artSize = minOf(this.maxWidth * 0.39f, 138.dp)

        Column(Modifier.padding(end = if (showArt) artSize else 0.dp)) {
            Row(
                modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onToggleBalance).heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.home_balance), color = muted, style = MaterialTheme.typography.bodyMedium)
                Icon(
                    painterResource(if (hidden) UiR.drawable.pp_ui_hide else UiR.drawable.pp_ui_eye),
                    contentDescription = stringResource(
                        if (hidden) R.string.home_show_balance else R.string.home_hide_balance,
                    ),
                    modifier = Modifier.size(19.dp),
                    tint = muted,
                )
            }

            BasicText(
                text = amount,
                style = MaterialTheme.typography.displayMedium.copy(color = foreground),
                autoSize = PreferSingleLine(maxFontSize = 42.sp, minFontSize = 14.sp),
            )
        }

        // Иллюстрация не участвует в измерении шапки и не сдвигает список активов.
        Box(Modifier.matchParentSize().wrapContentSize(Alignment.CenterEnd, unbounded = true)) {
            androidx.compose.animation.AnimatedVisibility(
                visible = showArt,
                enter = fadeIn() + scaleIn(initialScale = .86f),
                exit = fadeOut() + scaleOut(targetScale = .86f),
            ) {
                val lastIssue = remember { issue }
                (issue ?: lastIssue)?.let {
                    offlineArtwork(it, Modifier.size(artSize))
                }
            }
        }
    }
}

@Composable
private fun BalanceDailyChange(pricePercentage24h: Double?, dark: Boolean, muted: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val positive = pricePercentage24h == null || pricePercentage24h >= 0
        val changeColor = if (positive) Color(0xFF8BF0CB) else Color(0xFFFFC5BC)

        Row(
            modifier = Modifier.background(
                if (dark) changeColor.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.16f),
                RoundedCornerShape(9.dp),
            ).padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painterResource(R.drawable.home_change),
                null,
                Modifier.size(15.dp).scale(1f, if (positive) 1f else -1f),
                tint = changeColor,
            )
            Text(
                pricePercentage24h?.percentChange() ?: "—",
                style = MaterialTheme.typography.labelMedium,
                color = changeColor,
            )
        }

        Text(stringResource(R.string.home_change_period), style = MaterialTheme.typography.labelSmall, color = muted)
    }
}

@Composable
private fun BalanceAction(modifier: Modifier, title: String, icon: Int, primary: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        colors.isGraphite && primary -> colors.primary
        colors.isGraphite -> colors.primary.copy(alpha = 0.07f)
        primary -> Color.White
        else -> Color.White.copy(alpha = 0.15f)
    }
    val foreground = when {
        colors.isGraphite && primary -> colors.onPrimary
        colors.isGraphite -> colors.onBackground
        primary -> colors.primary
        else -> Color.White
    }

    val border = when {
        primary -> null
        colors.isGraphite -> BorderStroke(1.dp, colors.onPrimaryContainer.copy(alpha = 0.24f))
        else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
    }

    Surface(
        modifier = modifier,
        onClick = onClick,
        color = background,
        contentColor = foreground,
        shape = MaterialTheme.shapes.medium,
        border = border,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Icon(painterResource(icon), null, Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}
