package com.profpay.feature.transfer.presentation.send.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.ui.components.sot.PrismIcon
import com.profpay.core.ui.components.sot.TransferPrism
import com.profpay.feature.transfer.R
import com.profpay.feature.transfer.presentation.model.SendQuote
import com.profpay.feature.transfer.presentation.model.TransferReview
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import java.math.BigDecimal
import com.profpay.core.ui.R as UiR

@Composable
internal fun TransferConfirmation(
    review: TransferReview,
    rate: BigDecimal,
    enabled: Boolean,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transfer = review.transfer
    val contract = review.recipient?.isContract == true
    val insufficient = review.recipient != null && !review.canConfirm
    var warning by remember(review) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val compact = windowHeight < 715.dp
        val inset = if (compact) 12.dp else 16.dp

        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            ReviewHeader(transfer, rate, enabled, compact, onClose)
            TransferBreakdown(
                review = review,
                rate = rate,
                modifier = Modifier
                    .background(colors.surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .padding(start = inset, end = inset, top = inset),
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(start = inset, end = inset, bottom = inset),
        ) {
            TransferTotal(review, rate)
            Text(
                text = when {
                    insufficient -> stringResource(R.string.transfer_no_received_amount)
                    contract -> stringResource(R.string.transfer_contract_warning)
                    compact -> stringResource(R.string.transfer_irreversible)
                    else -> stringResource(R.string.transfer_check_address)
                },
                textAlign = TextAlign.Center,
                color = if (insufficient) colors.error else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = if (compact) 9.dp else 13.dp),
            )
            SwipeToConfirm(
                enabled = enabled && review.canConfirm && !warning,
                actionDescription = stringResource(R.string.transfer_confirm_description),
                label = when {
                    review.recipient == null -> stringResource(R.string.transfer_checking_address)
                    insufficient -> stringResource(R.string.transfer_insufficient_funds)
                    else -> stringResource(R.string.transfer_swipe_to_send)
                },
                onConfirm = { if (contract) warning = true else onConfirm() },
                onAccessibleConfirm = { warning = true },
            )
        }
    }

    if (warning && enabled && review.canConfirm) {
        AlertDialogWidget(
            onDismissRequest = { warning = false },
            onConfirmation = {
                warning = false
                onConfirm()
            },
            dialogTitle = stringResource(
                if (contract) R.string.transfer_contract_address else R.string.transfer_confirm_question,
            ),
            dialogText = if (contract) {
                stringResource(R.string.transfer_contract_notice, transfer.token.shortName)
            } else {
                stringResource(
                    R.string.transfer_confirm_notice,
                    transfer.amount.tokenAmount(),
                    transfer.token.shortName,
                    transfer.addressReceiver,
                )
            },
            textConfirmButton = stringResource(
                if (contract) R.string.transfer_confirm_continue else R.string.transfer_confirm,
            ),
            textDismissButton = stringResource(R.string.transfer_back),
            icon = if (contract) Icons.Default.Warning else null,
        )
    }
}

@Composable
private fun ReviewHeader(
    transfer: SendQuote,
    rate: BigDecimal,
    enabled: Boolean,
    compact: Boolean,
    onClose: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(if (compact) 15.dp else 23.dp), contentAlignment = Alignment.Center) {
        Spacer(Modifier.size(38.dp, 4.dp).background(Color.White.copy(alpha = 0.32f), CircleShape))
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 19.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = stringResource(R.string.transfer_review_title),
            style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
            autoSize = PreferSingleLine(maxFontSize = 18.sp, minFontSize = 14.sp),
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose, enabled = enabled) {
            Icon(
                painterResource(UiR.drawable.pp_ui_close),
                contentDescription = stringResource(R.string.transfer_close),
                tint = Color.White,
                modifier = Modifier
                    .size(32.dp)
                    .background(Color.White.copy(alpha = 0.12f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(7.dp),
            )
        }
    }

    ReviewAmount(transfer, rate, compact, Modifier.padding(start = 20.dp, end = 16.dp, bottom = if (compact) 8.dp else 12.dp))
}

@Composable
private fun ReviewAmount(
    transfer: SendQuote,
    rate: BigDecimal,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val symbol = transfer.token.shortName
    val amount = transfer.amount.tokenAmount()
    val dollars = transfer.amount.asDollars(symbol, rate)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val artwork = minOf(this.maxWidth * 0.35f, if (compact) 64.dp else 115.dp)

        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.displayMedium.copy(color = Color.White)
        val minAmount = measurer.measure(amount, style.copy(fontSize = 14.sp)).size.width
        val symbolWidth = measurer.measure(symbol, MaterialTheme.typography.titleMedium).size.width
        val needed = with(LocalDensity.current) { (minAmount + symbolWidth).toDp() + 8.dp }
        val showPrism = needed + artwork + 8.dp <= this.maxWidth && amount.length <= 8

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    BasicText(
                        text = amount,
                        style = style,
                        autoSize = PreferSingleLine(
                            minFontSize = 13.sp,
                            maxFontSize = if (compact) 34.sp else 41.sp,
                        ),
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                    )
                    Text(
                        text = symbol,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                Text(
                    text = dollars?.let { "≈ $it" } ?: "—",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                )
            }

            if (showPrism) {
                TransferPrism(PrismIcon.Shield, modifier = Modifier.size(artwork))
            }
        }
    }
}
