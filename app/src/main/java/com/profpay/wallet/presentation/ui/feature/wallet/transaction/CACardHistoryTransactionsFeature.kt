package com.profpay.wallet.presentation.ui.feature.wallet.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.feature.transaction.TransactionCard
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressSheet
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.ui.theme.greenColor
import java.math.BigInteger
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val detailDate = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag("ru"))

internal fun BigInteger?.historyAmount(hidden: Boolean): String = when {
    hidden -> "••••• TRX"
    this == null -> "—"
    else -> when (signum()) {
        1 -> "+"
        -1 -> "−"
        else -> ""
    } + abs().toTokenAmount().feeAmount() + " TRX"
}

private fun TransactionSummary.displayAmount(address: String, hidden: Boolean): String {
    if (hidden) return "••••• TRX"

    return when {
        statusCode != TransactionStatusCode.SUCCESS || senderAddress == receiverAddress ->
            "${amount.toTokenAmount().feeAmount()} TRX"
        senderAddress == address -> (-amount).historyAmount(false)
        else -> amount.historyAmount(false)
    }
}

private data class TransferDisplay(
    val title: String,
    val route: String,
    val amount: String,
    val icon: Int,
    val tint: Color,
)

@Composable
private fun TransactionSummary.display(address: String, hidden: Boolean): TransferDisplay {
    val colors = MaterialTheme.colorScheme
    val self = senderAddress == receiverAddress
    val outgoing = senderAddress == address
    val other = if (outgoing) receiverAddress else senderAddress

    val status = when (statusCode) {
        TransactionStatusCode.PENDING -> "В обработке"
        TransactionStatusCode.FAILED -> "Ошибка"
        TransactionStatusCode.UNKNOWN -> "Статус неизвестен"
        TransactionStatusCode.SUCCESS -> null
    }

    val (icon, tint) = when {
        statusCode == TransactionStatusCode.FAILED -> R.drawable.pp_close to colors.error
        status != null -> R.drawable.pp_clock to colors.onSurfaceVariant
        self -> R.drawable.pp_swap to colors.primary
        outgoing -> R.drawable.pp_send to colors.primary
        else -> R.drawable.pp_get to colors.greenColor
    }

    val amount = remember(this, address, hidden) { displayAmount(address, hidden) }
    val route = when {
        self -> "Перевод себе"
        outgoing -> "На ${formatAddress(other, 5)}"
        else -> "От ${formatAddress(other, 5)}"
    }

    val title = when {
        self -> "Перевод себе"
        outgoing -> "Отправлено"
        else -> "Получено"
    }

    return TransferDisplay(
        title = status ?: title,
        route = if (status == null) route else "$status · $route",
        amount = amount,
        icon = icon,
        tint = tint,
    )
}

@Composable
internal fun CACardHistoryTransactionsFeature(
    transaction: TransactionSummary,
    address: String,
    hidden: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val display = transaction.display(address, hidden)
    TransactionCard(
        details = display.route,
        amount = display.amount,
        iconRes = display.icon,
        tint = display.tint,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
internal fun CentralTransferDetails(
    transaction: TransactionSummary,
    address: String,
    hidden: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val display = transaction.display(address, hidden)
    val outgoing = transaction.senderAddress == address
    val other = if (outgoing) transaction.receiverAddress else transaction.senderAddress
    val date = Instant.ofEpochMilli(transaction.timestamp).atZone(ZoneId.systemDefault()).format(detailDate)

    AddressSheet("Детали операции", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painterResource(display.icon),
                contentDescription = null,
                modifier = Modifier.size(48.dp).background(display.tint.copy(alpha = 0.11f), CircleShape).padding(11.dp),
                tint = display.tint,
            )
            Text(display.title, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text(display.amount, style = MaterialTheme.typography.headlineLarge, color = display.tint)

            Column(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .background(colors.surface, RoundedCornerShape(18.dp))
                    .padding(horizontal = 15.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DetailLine(if (outgoing) "Получатель" else "Отправитель", formatAddress(other, 5))
                DetailLine("Дата", date)
                DetailLine("Сеть", "TRON")
            }

            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(17.dp)) {
                Text("К истории", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
    }
}
