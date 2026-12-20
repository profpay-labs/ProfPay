package com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.horizontalListsTrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import com.profpay.wallet.presentation.ui.components.feature.transaction.TransactionCardType
import com.profpay.wallet.presentation.ui.components.feature.transaction.TransactionHistoryList
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.GroupedTransactions
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.launch

private val filters = listOf("Все", "Исходящие", "Входящие")

@Composable
internal fun TransactionsHPagerWalletAddressFeature(
    groupedTransactions: GroupedTransactions?,
    card: TransactionCardType.WA?,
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
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        ),
                        autoSize = PreferSingleLine(maxFontSize = 13.sp, minFontSize = 10.sp),
                    )
                }
            }
        }

        if (groupedTransactions == null || card == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(bottom = getBottomPadding().dp),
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

                TransactionHistoryList(groupedTransaction = groups, type = card)
            }
        }
    }
}
