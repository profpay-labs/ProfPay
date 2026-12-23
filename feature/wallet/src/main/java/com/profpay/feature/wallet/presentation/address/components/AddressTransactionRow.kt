package com.profpay.feature.wallet.presentation.address.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.address.AddressTransactionUi
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.detailStrong
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.inlineAction
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun AddressTransactionRow(
    model: AddressTransactionUi,
    onClick: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography

    val amountColor = when {
        model.status == TransactionStatusCode.FAILED -> colors.error
        model.incoming && model.status == TransactionStatusCode.SUCCESS -> colors.greenColor
        else -> colors.onSurface
    }

    Column(modifier.fillMaxWidth().background(colors.surface)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.wallet_address_history_details),
                    onClick = onClick,
                )
                .heightIn(min = 63.dp)
                .padding(start = 13.dp, end = 15.dp, top = 10.dp, bottom = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val compact = this.maxWidth < 300.dp || LocalDensity.current.fontScale > 1.15f
            val figureWidth = this.maxWidth * (if (model.amount.length > 14) 0.46f else 0.38f)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransactionIcon(model, Modifier.size(if (compact) 33.dp else 39.dp))

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(model.title),
                        style = if (compact) styles.detailStrong else styles.bodySmall,
                        color = colors.onSurface,
                    )
                    Text(model.details, style = styles.labelSmall, color = colors.onSurfaceVariant)
                }

                Column(
                    modifier = Modifier.widthIn(max = figureWidth),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    BasicText(
                        text = model.amount,
                        style = styles.bodySmall.copy(
                            color = amountColor,
                            textAlign = TextAlign.End,
                        ),
                        autoSize = PreferSingleLine(maxFontSize = 14.sp, minFontSize = 11.sp),
                    )
                    Text(model.time, style = styles.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }

        if (model.showGeneralReceiveCard) {
            Row(
                modifier = Modifier.padding(start = 63.dp, end = 14.dp, bottom = 8.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.primaryContainer)
                    .clickable(role = Role.Button, onClick = onAccept)
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.wallet_address_history_accept),
                    modifier = Modifier.weight(1f),
                    style = styles.inlineAction,
                    color = colors.onPrimaryContainer,
                )
                Icon(
                    painterResource(UiR.drawable.pp_ui_back), null,
                    Modifier.size(16.dp).rotate(180f), tint = colors.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun TransactionIcon(model: AddressTransactionUi, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite
    val (icon, tint, background) = when {
        model.status == TransactionStatusCode.FAILED -> Triple(
            UiR.drawable.pp_ui_close, colors.error, colors.errorContainer,
        )
        model.status == TransactionStatusCode.PENDING -> Triple(
            UiR.drawable.pp_ui_clock, colors.onSurfaceVariant, colors.surfaceVariant,
        )
        model.betweenCells -> Triple(
            UiR.drawable.pp_ui_swap,
            if (dark) Color(0xFFC1A8FF) else Color(0xFF754AC7),
            if (dark) Color(0xFF342B4C) else Color(0xFFF1EBFF),
        )
        model.incoming -> Triple(
            UiR.drawable.pp_ui_get, colors.greenColor, if (dark) Color(0xFF203D34) else Color(0xFFE2F6EF),
        )
        else -> Triple(UiR.drawable.pp_ui_send, colors.primary, colors.primaryContainer)
    }

    Box(modifier.background(background, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tint)
    }
}
