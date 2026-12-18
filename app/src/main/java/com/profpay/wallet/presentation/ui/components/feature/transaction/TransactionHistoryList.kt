package com.profpay.wallet.presentation.ui.components.feature.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru"))

@Composable
internal fun TransactionHistoryList(
    groupedTransaction: List<List<TransactionSummary>>,
    type: TransactionCardType.WA,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    val bottomPadding = getBottomPadding().dp

    if (groupedTransaction.isEmpty()) {
        Box(modifier.fillMaxSize().padding(bottom = bottomPadding), contentAlignment = Alignment.Center) {
            Text(
                text = "Операций пока нет",
                style = styles.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 12.dp + bottomPadding),
    ) {
        groupedTransaction.forEach { day ->
            val first = day.firstOrNull() ?: return@forEach
            item(contentType = "date") {
                val date = Instant.ofEpochMilli(first.timestamp).atZone(ZoneId.systemDefault()).format(dayFormat)
                Text(
                    text = date,
                    modifier = Modifier.padding(start = 4.dp, top = 15.dp, bottom = 8.dp),
                    style = styles.bodySmall,
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant,
                )
            }

            itemsIndexed(
                items = day,
                key = { _, tx -> tx.transactionId },
                contentType = { _, _ -> "transaction" },
            ) { index, transaction ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.background(colors.surface).padding(start = 63.dp, end = 15.dp),
                        color = colors.outlineVariant,
                    )
                }

                val top = if (index == 0) 21.dp else 0.dp
                val bottom = if (index == day.lastIndex) 21.dp else 0.dp
                val row = Modifier.clip(RoundedCornerShape(top, top, bottom, bottom))
                UnifiedTransactionCard(transaction, type, row)
            }
        }
    }
}
