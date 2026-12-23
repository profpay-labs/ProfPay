package com.profpay.feature.wallet.presentation.archive

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.archive.components.ArchivedCellsList
import com.profpay.feature.wallet.presentation.archive.components.EmptyArchive
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.theme.transparent
import kotlinx.coroutines.launch

private val archiveTabTitles = listOf(R.string.wallet_archive_all, R.string.wallet_archive_funded)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ColumnScope.ArchivedCellsScreen(
    token: TokenType,
    addresses: List<AddressWithTokensLocal>,
    bottomPadding: Dp,
    onOpenAddress: (String) -> Unit,
) {
    val addressesWithFunds = remember(addresses, token) {
        addresses.filter { entry ->
            entry.tokens.any { it.tokenName == token.tokenName && it.availableBalance.signum() > 0 }
        }
    }

    ArchiveIntro()

    CustomBottomCard(
        modifier = Modifier.weight(0.8f),
        modifierColumn = Modifier.padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val pagerState = rememberPagerState(pageCount = { archiveTabTitles.size })

        ArchiveTabs(pagerState)
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
            val list = if (page == 0) addresses else addressesWithFunds

            if (list.isNotEmpty()) {
                ArchivedCellsList(
                    addresses = list,
                    tokenName = token.tokenName,
                    bottomPadding = bottomPadding,
                    onOpenAddress = onOpenAddress,
                )
            } else {
                val emptyMessage = if (page == 0) {
                    stringResource(R.string.wallet_archive_empty)
                } else {
                    stringResource(R.string.wallet_archive_funded_empty)
                }

                Box(Modifier.padding(bottom = bottomPadding)) {
                    EmptyArchive(emptyMessage)
                }
            }
        }
    }
}

@Composable
private fun ArchiveIntro() {
    Card(
        modifier = Modifier
            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(15.dp)),
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 8.dp, horizontal = 12.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.wallet_archive_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(6.dp))
            Text(stringResource(R.string.wallet_archive_description), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ArchiveTabs(pagerState: PagerState) {
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    TabRow(
        modifier = Modifier.padding(horizontal = 8.dp),
        selectedTabIndex = pagerState.currentPage,
        containerColor = colors.transparent,
        divider = {},
    ) {
        archiveTabTitles.forEachIndexed { index, title ->
            Tab(
                selectedContentColor = colors.primary,
                unselectedContentColor = colors.onSurfaceVariant,
                selected = pagerState.currentPage == index,
                onClick = {
                    scope.launch {
                        pagerState.scrollToPage(index)
                    }
                },
                text = { Text(stringResource(title), style = MaterialTheme.typography.labelLarge, maxLines = 2) },
            )
        }
    }
}
