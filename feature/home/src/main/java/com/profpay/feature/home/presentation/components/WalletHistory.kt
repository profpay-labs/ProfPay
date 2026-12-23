package com.profpay.feature.home.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.feature.home.R
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.greenColor
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.profpay.core.ui.R as UiR

private val clock = DateTimeFormatter.ofPattern("HH:mm")
private val day = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru"))
private val fullDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))

private fun TransactionSummary.localTime() = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())

@Composable
private fun LocalDate.label(): String {
    val today = LocalDate.now()
    return when (this) {
        today -> stringResource(R.string.home_today)
        today.minusDays(1) -> stringResource(R.string.home_yesterday)
        else -> format(if (year == today.year) day else fullDate)
    }
}

@Composable
internal fun EmptyHistory() {
    Text(
        stringResource(R.string.home_empty_history),
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun WalletHistory(
    transactions: LazyPagingItems<TransactionSummary>,
    walletId: Long,
    rate: BigDecimal,
    hidden: Boolean,
    bottomPadding: Dp = 0.dp,
    onClick: (Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val snapshot = transactions.itemSnapshotList
    val load = transactions.loadState
    val previousWallet = snapshot.items.firstOrNull()?.let { it.walletId != walletId } == true

    if (previousWallet || (snapshot.isEmpty() && load.refresh is LoadState.Loading)) {
        HistoryLoading()
        return
    }

    if (snapshot.isEmpty()) {
        if (load.refresh is LoadState.Error) HistoryRetry(transactions::retry) else EmptyHistory()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp + bottomPadding),
    ) {
        if (load.prepend is LoadState.Error) {
            item(key = "prepend-retry") { HistoryRetry(transactions::retry) }
        }

        items(
            count = snapshot.size,
            key = transactions.itemKey { it.transactionId },
            contentType = { "transaction" },
        ) { index ->
            val transaction = transactions[index] ?: return@items
            val date = transaction.localTime().toLocalDate()
            val first = date != snapshot.getOrNull(index - 1)?.localTime()?.toLocalDate()
            val last = date != snapshot.getOrNull(index + 1)?.localTime()?.toLocalDate()

            if (first) {
                Text(
                    date.label(),
                    Modifier.padding(start = 3.dp, top = 24.dp, bottom = 12.dp),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            WalletTransactionRow(transaction, rate, hidden, first, last, recent = false, onClick)
        }

        when (load.append) {
            LoadState.Loading -> item(key = "append-loading") { HistoryLoading() }
            is LoadState.Error -> item(key = "append-retry") { HistoryRetry(transactions::retry) }
            is LoadState.NotLoading -> Unit
        }
    }
}

@Composable
private fun HistoryLoading() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp))
    }
}

@Composable
private fun HistoryRetry(onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        TextButton(onClick = onRetry) { Text(stringResource(R.string.home_retry_history)) }
    }
}

@Composable
internal fun WalletTransactionRow(
    tx: TransactionSummary,
    rate: BigDecimal,
    hidden: Boolean,
    firstInGroup: Boolean,
    lastInGroup: Boolean,
    recent: Boolean,
    onClick: (Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val succeeded = tx.statusCode == TransactionStatusCode.SUCCESS
    val incoming = succeeded && tx.type == TransactionType.RECEIVE
    val failed = tx.statusCode == TransactionStatusCode.FAILED

    val foreground = when {
        failed -> colors.error
        incoming -> colors.greenColor
        else -> colors.onSurface
    }

    val title = when (tx.statusCode) {
        TransactionStatusCode.PENDING -> stringResource(R.string.home_pending)
        TransactionStatusCode.FAILED -> stringResource(R.string.home_failed)
        TransactionStatusCode.UNKNOWN -> stringResource(R.string.home_unknown_status)
        TransactionStatusCode.SUCCESS -> when (tx.type) {
            TransactionType.RECEIVE -> stringResource(R.string.home_received)
            TransactionType.SEND -> stringResource(R.string.home_sent)
            TransactionType.BETWEEN_YOURSELF -> stringResource(R.string.home_between_cells)
            TransactionType.CENTRAL_ADDRESS -> stringResource(R.string.home_central_address)
            TransactionType.TRIGGER_SMART_CONTRACT -> stringResource(R.string.home_contract)
            TransactionType.UNKNOWN -> stringResource(R.string.home_transaction)
        }
    }

    val icon = when (tx.type) {
        TransactionType.RECEIVE -> UiR.drawable.pp_ui_get
        TransactionType.SEND -> UiR.drawable.pp_ui_send
        else -> UiR.drawable.pp_ui_swap
    }

    val sign = when {
        incoming -> "+"
        succeeded && tx.type == TransactionType.SEND -> "−"
        else -> ""
    }

    val localTime = tx.localTime()
    val time = localTime.format(clock)

    val amount = tx.amount.toTokenAmount()
    val quantity = if (hidden) "•••• ${tx.tokenName}" else "$sign${amount.tokenAmount()} ${tx.tokenName}"
    val fiat = if (hidden) "••••" else amount.asDollars(tx.tokenName, rate) ?: "—"
    val subtitle = if (recent) stringResource(R.string.home_transaction_time, localTime.toLocalDate().label(), time) else time

    val top = if (firstInGroup) 20.dp else 0.dp
    val bottom = if (lastInGroup) 20.dp else 0.dp
    val shape = RoundedCornerShape(top, top, bottom, bottom)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .clickable { onClick(tx.transactionId) }
            .padding(horizontal = 15.dp),
    ) {
        if (!firstInGroup) HorizontalDivider(Modifier.padding(start = 52.dp))

        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tint = when {
                failed -> colors.errorContainer
                incoming -> colors.greenColor.copy(alpha = 0.13f)
                else -> colors.surfaceVariant
            }
            Box(Modifier.size(40.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(21.dp), tint = foreground)
            }

            BoxWithConstraints(Modifier.weight(1f)) {
                val compact = this.maxWidth.value / LocalDensity.current.fontScale < 242f || quantity.length > 16

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(title, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodySmall)
                        Text(
                            quantity,
                            modifier = if (compact) Modifier.fillMaxWidth() else Modifier,
                            style = MaterialTheme.typography.bodySmall,
                            color = foreground,
                        )
                    }

                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            subtitle,
                            modifier = Modifier.padding(end = 8.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(fiat, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
