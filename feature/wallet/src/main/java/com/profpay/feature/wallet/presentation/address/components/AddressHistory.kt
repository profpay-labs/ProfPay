package com.profpay.feature.wallet.presentation.address.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.address.toAddressTransaction
import com.profpay.feature.wallet.presentation.components.sot.sotTitle
import com.profpay.feature.wallet.presentation.history.GroupedTransactions
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.detailStrong
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val filters = listOf(
    R.string.wallet_address_filter_all,
    R.string.wallet_address_filter_sent,
    R.string.wallet_address_filter_received,
)

@Composable
internal fun AddressHistory(
    groupedTransactions: GroupedTransactions?,
    cell: WalletAddressLocal?,
    cells: Map<String, WalletAddressLocal>,
    bottomPadding: Dp,
    onDetails: (TransactionSummary) -> Unit,
    onAccept: (TransactionSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val pager = rememberPagerState(pageCount = { filters.size })
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(12.dp)

    Column(modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                .background(if (colors.isGraphite) Color(0xFF20272C) else Color(0xFFE5EBF5), RoundedCornerShape(15.dp))
                .selectableGroup()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            filters.forEachIndexed { index, label ->
                val selected = index == pager.currentPage
                val highlight = if (selected) {
                    Modifier.shadow(2.dp, shape)
                        .background(if (colors.isGraphite) Color(0xFF30403D) else colors.surface)
                } else {
                    Modifier
                }

                Box(
                    modifier = Modifier.weight(if (index == 0) 0.73f else if (index == 1) 1.22f else 1.15f)
                        .then(highlight).clip(shape)
                        .selectable(selected, role = Role.Tab) {
                            scope.launch { pager.animateScrollToPage(index) }
                        }
                        .heightIn(min = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = stringResource(label),
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        ),
                        autoSize = PreferSingleLine(maxFontSize = 13.sp, minFontSize = 10.sp),
                    )
                }
            }
        }

        if (groupedTransactions == null || cell == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = bottomPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                val groups = when (page) {
                    0 -> groupedTransactions.all
                    1 -> groupedTransactions.sender
                    else -> groupedTransactions.receiver
                }

                AddressHistoryList(
                    groups = groups,
                    cell = cell,
                    cells = cells,
                    bottomPadding = bottomPadding,
                    onDetails = onDetails,
                    onAccept = onAccept,
                )
            }
        }
    }
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru"))

@Composable
private fun AddressHistoryList(
    groups: List<List<TransactionSummary>>,
    cell: WalletAddressLocal,
    cells: Map<String, WalletAddressLocal>,
    bottomPadding: Dp,
    onDetails: (TransactionSummary) -> Unit,
    onAccept: (TransactionSummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    val resources = LocalContext.current.resources
    val configuration = LocalConfiguration.current

    if (groups.isEmpty()) {
        Box(modifier.fillMaxSize().padding(bottom = bottomPadding), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.wallet_address_history_empty),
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
        groups.forEach { day ->
            val first = day.firstOrNull() ?: return@forEach
            item(contentType = "date") {
                val date = Instant.ofEpochMilli(first.timestamp).atZone(ZoneId.systemDefault()).format(dayFormat)
                Text(
                    text = date,
                    modifier = Modifier.padding(start = 4.dp, top = 15.dp, bottom = 8.dp),
                    style = styles.detailStrong,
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
                val model = remember(transaction, cell, cells, resources, configuration) {
                    transaction.toAddressTransaction(
                        cell = cell,
                        cells = cells,
                        sotTitle = { it.sotTitle(resources) },
                        getString = resources::getString,
                    )
                }

                AddressTransactionRow(
                    model = model,
                    onClick = { onDetails(transaction) },
                    onAccept = { onAccept(transaction) },
                    modifier = row,
                )
            }
        }
    }
}
