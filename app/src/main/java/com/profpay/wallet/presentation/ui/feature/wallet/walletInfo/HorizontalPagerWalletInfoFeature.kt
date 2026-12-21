package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import java.math.BigDecimal

@Composable
internal fun HorizontalPagerWalletInfoFeature(
    pagerState: PagerState,
    walletName: String,
    tokens: List<TokenLocal>,
    changes: Map<String, Double>,
    rate: BigDecimal,
    recentTransactions: List<TransactionSummary>,
    hidden: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Boolean,
    onWalletClick: () -> Unit,
    onBack: () -> Unit,
    onShowHistory: () -> Unit,
    onTokenClick: (String) -> Unit,
    onTransactionClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    history: @Composable () -> Unit = { EmptyHistory() },
    balance: @Composable () -> Unit,
) {
    val bottom = getBottomPadding().dp
    val compact = compactScreenHeight
    val colors = MaterialTheme.colorScheme

    HorizontalPager(pagerState, modifier.fillMaxSize()) { page ->
        val headerHeight = if (page == 0) 355.dp else 132.dp

        val offline = page == 0 && LocalConnection.current.issue != null
        Column(Modifier.fillMaxSize().walletBackdrop(headerHeight, offline)) {
            if (page == 0) {
                CustomTopAppBar(title = walletName, onWalletClick = onWalletClick, showNetwork = true)

                WalletPullRefresh(refreshing, onRefresh) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)) {
                            balance()

                            Column(
                                Modifier.fillMaxWidth()
                                    .background(colors.background, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                                    .padding(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = if (compact) 12.dp else 20.dp,
                                        bottom = 20.dp + bottom,
                                    ),
                            ) {
                                Text(
                                    "Активы",
                                    Modifier.padding(start = 4.dp, bottom = if (compact) 8.dp else 14.dp),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                WalletAssets(tokens, changes, rate, hidden, onTokenClick)

                                RecentTransactions(recentTransactions, rate, hidden, onShowHistory, onTransactionClick)
                            }
                            // Только свободное пространство растягивается до нижнего края.
                            Spacer(Modifier.weight(1f).fillMaxWidth().background(colors.background))
                        }
                    }
                }
            } else {
                CustomTopAppBar("История операций", goToBack = onBack, showNetwork = true)

                WalletPullRefresh(refreshing, onRefresh) {
                    CustomBottomCard {
                        history()
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentTransactions(
    transactions: List<TransactionSummary>,
    rate: BigDecimal,
    hidden: Boolean,
    onShowHistory: () -> Unit,
    onTransactionClick: (Long) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = if (compactScreenHeight) 6.dp else 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Последние операции", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)

        TextButton(onClick = onShowHistory, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text("Все", style = MaterialTheme.typography.bodyMedium)
            Icon(painterResource(R.drawable.pp_right), null, Modifier.size(16.dp))
        }
    }

    if (transactions.isEmpty()) {
        EmptyHistory()
    } else {
        transactions.forEachIndexed { index, tx ->
            WalletTransactionRow(
                tx = tx,
                rate = rate,
                hidden = hidden,
                firstInGroup = index == 0,
                lastInGroup = index == transactions.lastIndex,
                recent = true,
                onClick = onTransactionClick,
            )
        }
    }
}
