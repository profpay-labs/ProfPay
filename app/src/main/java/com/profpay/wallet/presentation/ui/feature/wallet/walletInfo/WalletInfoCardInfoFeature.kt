package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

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
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.data.transfer.service.WalletHistoryStatus
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.connection.OfflinePrism
import com.profpay.wallet.presentation.ui.connection.StatusChip
import com.profpay.wallet.presentation.ui.shared.utils.dollars
import com.profpay.wallet.presentation.ui.shared.utils.percentChange
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.math.BigInteger

@Composable
fun WalletInfoCardInfoFeature(
    syncStatus: WalletHistoryStatus,
    totalBalance: BigInteger,
    pricePercentage24h: Double?,
    setIsOpenSheetChoiceTokenToSend: () -> Unit,
    goToWalletSystemTRX: () -> Unit,
    hidden: Boolean = false,
    onToggleBalance: () -> Unit = {},
    hasValuation: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite
    val connection = LocalConnection.current
    val issue = connection.issue
    val foreground = if (dark) colors.onBackground else Color.White
    val muted = if (dark) Color(0xFFC2CED1) else Color.White.copy(alpha = 0.92f)

    Column(Modifier.fillMaxWidth().padding(start = 21.dp, end = 21.dp, bottom = 22.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val amount = when {
                hidden -> "••••••"
                !hasValuation -> "—"
                else -> totalBalance.toTokenAmount().dollars()
            }
            val showArt = issue != null && maxWidth >= 280.dp && amount.length <= 13 &&
                LocalDensity.current.fontScale <= 1.3f
            val artSize = minOf(maxWidth * 0.39f, 138.dp)

            Column(Modifier.padding(end = if (showArt) artSize else 0.dp)) {
                Row(
                    modifier = Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onToggleBalance).heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Общий баланс", color = muted, style = MaterialTheme.typography.bodyMedium)
                    Icon(
                        painterResource(if (hidden) R.drawable.pp_hide else R.drawable.pp_eye),
                        if (hidden) "Показать баланс" else "Скрыть баланс",
                        Modifier.size(19.dp),
                        tint = muted,
                    )
                }

                val fontSize = when {
                    amount.length > 16 -> 25.sp
                    amount.length > 12 -> 33.sp
                    else -> 42.sp
                }
                BasicText(
                    text = amount,
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = fontSize, letterSpacing = (-0.035).em, color = foreground,
                    ),
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = fontSize),
                    maxLines = 1,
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
                        OfflinePrism(it, Modifier.size(artSize))
                    }
                }
            }
        }

        AnimatedContent(
            targetState = issue,
            modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "Состояние баланса",
        ) { problem ->
            if (problem != null) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StatusChip(problem, prism = true, onClick = connection.details)
                    Text(
                        syncStatus.lastSyncLabel()?.let { "Данные на $it" } ?: "Нет данных об обновлении",
                        Modifier.align(Alignment.CenterVertically),
                        style = MaterialTheme.typography.labelLarge,
                        color = muted,
                    )
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.align(Alignment.CenterVertically).padding(end = 4.dp),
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
                                painterResource(R.drawable.pp_change),
                                null,
                                Modifier.size(15.dp).scale(1f, if (positive) 1f else -1f),
                                tint = changeColor,
                            )
                            Text(pricePercentage24h?.percentChange() ?: "—", style = MaterialTheme.typography.labelMedium, color = changeColor)
                        }

                        Text("за 24 ч", style = MaterialTheme.typography.labelLarge, color = muted)
                    }

                    WalletSyncStatus(
                        status = syncStatus,
                        textColor = if (dark) muted else Color.White.copy(alpha = 0.94f),
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = maxWidth.value / LocalDensity.current.fontScale < 308f

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BalanceAction(
                    modifier = (if (stack) Modifier.fillMaxWidth() else Modifier.weight(0.92f))
                        .alpha(if (issue == null) 1f else .78f),
                    title = "Отправить",
                    icon = R.drawable.pp_send,
                    primary = issue == null,
                    onClick = { connection.whenOnline(setIsOpenSheetChoiceTokenToSend) },
                )
                BalanceAction(
                    modifier = if (stack) Modifier.fillMaxWidth() else Modifier.weight(1f),
                    title = "Системный TRX",
                    icon = R.drawable.pp_power,
                    primary = false,
                    onClick = goToWalletSystemTRX,
                )
            }
        }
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
            Text(title, style = MaterialTheme.typography.bodySmall)
        }
    }
}
