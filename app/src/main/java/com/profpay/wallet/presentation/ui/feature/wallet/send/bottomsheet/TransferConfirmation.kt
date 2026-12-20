package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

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
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import com.profpay.wallet.presentation.viewmodel.wallet.send.TransferReview
import java.math.BigDecimal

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
                    insufficient -> "После вычета расходов получателю ничего не останется."
                    contract -> "Получатель — смарт-контракт. Проверьте адрес."
                    compact -> "Перевод нельзя отменить."
                    else -> "Проверьте адрес. Перевод нельзя отменить."
                },
                textAlign = TextAlign.Center,
                color = if (insufficient) colors.error else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = if (compact) 9.dp else 13.dp),
            )
            SwipeToConfirm(
                enabled = enabled && review.canConfirm && !warning,
                actionDescription = "Подтвердить перевод",
                label = when {
                    review.recipient == null -> "Проверяем адрес…"
                    insufficient -> "Недостаточно средств"
                    else -> "Сдвиньте для перевода"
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
            dialogTitle = if (contract) "Адрес смарт-контракта" else "Подтвердить перевод?",
            dialogText = if (contract) {
                "Убедитесь, что контракт принимает ${transfer.tokenName.shortName}. " +
                    "Иначе средства могут быть безвозвратно потеряны."
            } else {
                "${transfer.amount.tokenAmount()} ${transfer.tokenName.shortName}\n${transfer.addressReceiver}\n\nПеревод нельзя отменить."
            },
            textConfirmButton = if (contract) "Продолжить" else "Подтвердить",
            textDismissButton = "Вернуться",
            icon = if (contract) Icons.Default.Warning else null,
        )
    }
}

@Composable
private fun ReviewHeader(
    transfer: ModelTransferFromBS,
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
            text = "Подтверждение перевода",
            style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 18.sp),
            maxLines = if (LocalDensity.current.fontScale <= 1.15f) 1 else 2,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose, enabled = enabled) {
            Icon(
                painterResource(R.drawable.pp_close),
                contentDescription = "Закрыть",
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
    transfer: ModelTransferFromBS,
    rate: BigDecimal,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val symbol = transfer.tokenName.shortName
    val amount = transfer.amount.tokenAmount()
    val dollars = transfer.amount.asDollars(symbol, rate)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val artwork = minOf(maxWidth * 0.35f, if (compact) 64.dp else 115.dp)

        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.displayMedium.copy(color = Color.White, fontFeatureSettings = "pnum")
        val minAmount = measurer.measure(amount, style.copy(fontSize = 14.sp)).size.width
        val symbolWidth = measurer.measure(symbol, MaterialTheme.typography.titleMedium).size.width
        val needed = with(LocalDensity.current) { (minAmount + symbolWidth).toDp() + 8.dp }
        val fitsOnOneLine = needed <= maxWidth

        val showPrism = needed + artwork + 8.dp <= maxWidth && amount.length <= 8

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    BasicText(
                        text = amount,
                        style = style,
                        maxLines = if (fitsOnOneLine) 1 else Int.MAX_VALUE,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 13.sp,
                            maxFontSize = when {
                                !fitsOnOneLine -> 16.sp
                                compact -> 34.sp
                                else -> 41.sp
                            },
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
