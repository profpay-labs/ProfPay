package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.dollars
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.send.TransferReview
import java.math.BigDecimal

@Composable
internal fun TransferBreakdown(review: TransferReview, rate: BigDecimal, modifier: Modifier = Modifier) {
    val transfer = review.transfer
    val isTrx = transfer.tokenName == TokenName.TRX
    val colors = MaterialTheme.colorScheme

    Column(modifier.fillMaxWidth()) {
        TransferAddresses(transfer)

        Column(Modifier.padding(horizontal = 3.dp, vertical = 4.dp).animateContentSize()) {
            FeeLine("Комиссия", transfer.commission, rate, R.drawable.pp_power)
            val payer = review.recipient?.feePayer
            if (payer != null && payer != transfer.addressSender) {
                SummaryLine("Плательщик", "Системный TRX")
            }
            review.recipient?.activationFee?.let { FeeLine("Активация адреса", it, rate, R.drawable.pp_plus) }

            if (isTrx && review.receivedAmount != null && review.canConfirm) {
                SummaryLine("К зачислению", "${review.receivedAmount.tokenAmount()} TRX")
            } else if (!isTrx && review.recipient?.isActivated == false) {
                Text(
                    text = "Адрес получателя ещё не активирован в сети TRON.",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }
    }
}

@Composable
internal fun TransferTotal(review: TransferReview, rate: BigDecimal, modifier: Modifier = Modifier) {
    val transfer = review.transfer
    val isTrx = transfer.tokenName == TokenName.TRX
    val total = review.totalUsd(rate)
    val display = when {
        review.recipient == null -> "—"
        total != null -> "≈ ${total.dollars()}"
        isTrx -> "${transfer.amount.tokenAmount()} TRX"
        else -> "${transfer.amount.tokenAmount()} USDT + ${transfer.commission.feeAmount()} TRX"
    }

    Column(modifier.padding(horizontal = 3.dp)) {
        HorizontalDivider()
        SummaryLine(if (isTrx) "К списанию" else "Итого с комиссией", display, highlighted = true)
    }
}

@Composable
internal fun TransferResultDetails(review: TransferReview, event: TransferUiEvent) {
    val transfer = review.transfer
    val isTrx = transfer.tokenName == TokenName.TRX
    val colors = MaterialTheme.colorScheme

    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val gap = if (windowHeight < 715.dp) 2.dp else 4.dp
    Column(Modifier.fillMaxWidth().padding(horizontal = 3.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
        Text("Откуда", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        AddressText(transfer.addressSender, Modifier.padding(bottom = 7.dp))

        Text("Получатель", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        AddressText(transfer.addressReceiver, Modifier.padding(bottom = 7.dp))

        if (event is TransferUiEvent.Error && event.feeAddress != null) {
            Text("Адрес для оплаты комиссии", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            AddressText(event.feeAddress, Modifier.padding(bottom = 7.dp))
        }

        HorizontalDivider()
        SummaryLine("Сеть", if (isTrx) "TRON" else "TRON · TRC-20")

        // При сверке предыдущей заявки у нас есть только свежая оценка расходов.
        val confirmed = event is TransferUiEvent.Success
        val feeLabel = if (confirmed) "Комиссия" else "Расчётная комиссия"
        SummaryLine(feeLabel, "${transfer.commission.feeAmount()} TRX")

        review.recipient?.activationFee?.let { fee ->
            val label = if (confirmed) "Активация адреса" else "Оценка активации"
            SummaryLine(label, "${fee.feeAmount()} TRX")
        }
        if (confirmed && isTrx) {
            SummaryLine("Списано", "${transfer.amount.tokenAmount()} TRX")
        }
        if (event is TransferUiEvent.Pending && event.outcome == TransferOutcome.PENDING) {
            Text(event.message, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun TransferAddresses(transfer: ModelTransferFromBS) {
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable(transfer.addressSender) { mutableStateOf(false) }
    val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(200), label = "senderArrow")

    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.background, RoundedCornerShape(18.dp))
            .padding(start = 14.dp, end = 14.dp, top = 14.dp)
            .animateContentSize(),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Получатель", style = MaterialTheme.typography.bodySmall, fontSize = 13.sp, color = colors.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Image(painterResource(R.drawable.trx_tron), null, Modifier.size(16.dp))
                Text(
                    text = if (transfer.tokenName == TokenName.TRX) "TRON" else "TRON · TRC-20",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurface,
                )
            }
        }
        AddressText(transfer.addressReceiver, Modifier.padding(top = 8.dp, bottom = 12.dp))
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Свернуть адрес" else "Показать адрес отправителя",
                ) { expanded = !expanded }
                .heightIn(min = 48.dp)
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Откуда", style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp, color = colors.onSurfaceVariant)
            AddressText(
                text = if (expanded) transfer.addressSender else transfer.addressSender.shortAddress(),
                modifier = Modifier.weight(1f),
                align = TextAlign.End,
                highlight = expanded,
            )
            Icon(
                painterResource(R.drawable.pp_down), null,
                modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = angle },
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

internal fun String.shortAddress() = "${take(6)}…${takeLast(5)}"

@Composable
private fun AddressText(
    text: String,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    highlight: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val accent = SpanStyle(color = colors.primary, fontWeight = FontWeight.Bold)
    val address = buildAnnotatedString {
        if (highlight && text.length > 12) {
            withStyle(accent) { append(text.take(6)) }
            append(text.substring(6, text.length - 6))
            withStyle(accent) { append(text.takeLast(6)) }
        } else {
            append(text)
        }
    }

    val style = MaterialTheme.typography.bodyMedium.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
        textDirection = TextDirection.Ltr,
    )
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(modifier, contentAlignment = if (align == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart) {
        val width = measurer.measure(address, style, maxLines = 1).size.width
        // Если адрес не помещается, делим его поровну, не добавляя символы в сам адрес.
        val balanced = if (highlight && width > constraints.maxWidth) {
            val half = with(LocalDensity.current) { (width / 2f).toDp() }
            Modifier.widthIn(max = half + 2.dp)
        } else {
            Modifier
        }

        Text(text = address, style = style, textAlign = align, color = colors.onSurface, modifier = balanced)
    }
}

@Composable
private fun FeeLine(label: String, fee: BigDecimal, rate: BigDecimal, icon: Int) {
    val colors = MaterialTheme.colorScheme
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = windowHeight < 715.dp

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 43.dp else 53.dp)
            .padding(vertical = if (compact) 3.dp else 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = colors.primary)
            Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("${fee.feeAmount()} TRX", style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
            fee.asDollars("TRX", rate)?.let {
                Text("≈ $it", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, highlighted: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = windowHeight < 715.dp
    val rowHeight = if (highlighted) 49.dp else 40.dp

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) rowHeight - 8.dp else rowHeight)
            .padding(vertical = if (compact) 4.dp else 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = label,
            style = if (highlighted) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = if (highlighted) colors.onSurface else colors.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically).padding(end = 10.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontSize = if (highlighted) 18.sp else 14.sp,
            color = if (highlighted) colors.primary else colors.onSurface,
            textAlign = TextAlign.End,
        )
    }
}
