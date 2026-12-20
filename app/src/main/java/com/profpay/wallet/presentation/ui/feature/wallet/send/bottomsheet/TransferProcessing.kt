package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.send.TransferReview
import java.math.BigDecimal

@Composable
internal fun TransferProcessing(
    review: TransferReview,
    rate: BigDecimal,
    event: TransferUiEvent,
    reveal: () -> Float,
    onClose: () -> Unit,
) {
    val result = event.resultForSheet()
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable { mutableStateOf(false) }
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = expanded && result != null && windowHeight < 715.dp
    val prismSize by animateDpAsState(
        targetValue = when {
            compact -> 52.dp
            expanded -> 78.dp
            result == null -> 133.dp
            else -> 151.dp
        },
        animationSpec = tween(260),
        label = "prismSize",
    )

    Column(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TransferPrism(
                icon = result?.icon ?: PrismIcon.Hourglass,
                modifier = Modifier
                    .padding(top = if (expanded) 16.dp else 32.dp, bottom = if (compact) 5.dp else 13.dp)
                    .size(prismSize),
                reveal = reveal,
            )
            TransferStatusHeader(review, rate, result, expanded, compact)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (expanded) colors.surface else Color.Transparent,
                        RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    )
                    .padding(
                        start = 16.dp, end = 16.dp,
                        top = if (expanded) 12.dp else 0.dp,
                        bottom = if (result == null) 16.dp else 0.dp,
                    ),
            ) {
                DetailsButton(expanded) { expanded = !expanded }

                AnimatedVisibility(expanded) {
                    Column(Modifier.padding(top = 12.dp)) {
                        if (result == null) {
                            TransferBreakdown(review, rate)
                            TransferTotal(review, rate)
                        } else {
                            TransferResultDetails(review, event)
                        }
                    }
                }
            }
        }

        if (result != null) {
            ResultButton(result.action, expanded, onClose)
        }
    }
}

@Composable
private fun TransferStatusHeader(
    review: TransferReview,
    rate: BigDecimal,
    result: TransferResult?,
    expanded: Boolean,
    compact: Boolean,
) {
    val transfer = review.transfer
    val symbol = transfer.tokenName.shortName
    val subtitle = Color.White.copy(alpha = 0.88f)
    val amount = transfer.amount.tokenAmount()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = if (expanded) 14.dp else 21.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = result?.title ?: "Перевод в обработке",
            style = MaterialTheme.typography.headlineSmall,
            fontSize = if (expanded) 19.sp else 22.sp,
            color = Color.White,
            textAlign = TextAlign.Center,
        )

        if (result != null && result.message == null) {
            // Для TRX показываем сумму получателя. Полное списание остаётся в деталях.
            val received = review.receivedAmount?.tokenAmount() ?: amount
            val large = !expanded && received.length <= 11
            Text(
                text = buildAnnotatedString {
                    append(received)
                    withStyle(SpanStyle(fontSize = if (large) 20.sp else 16.sp)) { append(" $symbol") }
                },
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontSize = if (large) 31.sp else 21.sp,
                lineHeight = if (large) 38.sp else 27.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = if (compact) 4.dp else 9.dp),
            )
            if (compact) return@Column

            Text(
                text = "Получатель  ·  ${transfer.addressReceiver.shortAddress()}",
                color = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
            return@Column
        }

        AnimatedVisibility(result != null || !expanded) {
            Text(
                text = result?.message ?: "Дождитесь результата.\nНе отправляйте перевод повторно.",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = if (result == null) subtitle else Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = if (expanded) 10.dp else 16.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        ) {
            Text(
                text = "$amount $symbol",
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.alignByBaseline(),
            )
            val detail = if (expanded && result == null) {
                transfer.amount.asDollars(symbol, rate)?.let { "≈ $it" }
            } else {
                "· ${transfer.addressReceiver.shortAddress()}"
            }
            if (detail != null) {
                Text(
                    text = detail,
                    color = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
    }
}

@Composable
private fun DetailsButton(expanded: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(220), label = "detailsArrow")

    Button(
        onClick = onClick,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (expanded) colors.primaryContainer else Color.White.copy(alpha = 0.11f),
            contentColor = if (expanded) colors.primary else Color.White,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, if (expanded) Color.Transparent else Color.White.copy(alpha = 0.24f), shape),
    ) {
        Icon(painterResource(R.drawable.pp_receipt), null, Modifier.size(19.dp))
        Text(
            text = if (expanded) "Скрыть детали" else "Детали перевода",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Icon(painterResource(R.drawable.pp_down), null, Modifier.size(17.dp).graphicsLayer { rotationZ = angle })
    }
}

@Composable
private fun ResultButton(label: String, expanded: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val primary = expanded || colors.isGraphite

    Button(
        onClick = onClick,
        shape = RoundedCornerShape(17.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) colors.primary else Color.White,
            contentColor = if (primary) colors.onPrimary else colors.primary,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .background(if (expanded) colors.surface else Color.Transparent)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
            .heightIn(min = 51.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}
