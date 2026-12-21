package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.CustomTabRow
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.feature.wallet.walletArchivalSots.ArchivalAddressListFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletArchivalSots.EmptyArchivalListFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletArchivalSots.TopCardForArchivalAddressFeature
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.WalletArchivalSotViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WalletArchivalSotsScreen(
    tokenName: String,
    goToBack: () -> Unit,
    goToWalletAddress: (String, String) -> Unit,
    viewModel: WalletArchivalSotViewModel = hiltViewModel(),
) {
    val token = TokenName.entries.firstOrNull { it.tokenName == tokenName } ?: TokenName.USDT

    val addressWithTokensArchival by remember(viewModel, token.blockchainName) {
        viewModel.observeCells(token.blockchainName)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val addressesWithFunds = remember(addressWithTokensArchival, token) {
        addressWithTokensArchival.filter { entry ->
            entry.tokens.any { it.tokenName == token.tokenName && it.availableBalance.signum() > 0 }
        }
    }

    CustomScaffoldWallet { bottom ->
        CustomTopAppBar(title = "Архив сот", goToBack = { goToBack() })
        TopCardForArchivalAddressFeature(
            title = "Архив сот",
            text = "Список ваших замененных адресов сот.",
        )
        CustomBottomCard(
            modifier = Modifier.weight(0.8f),
            modifierColumn = Modifier.padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val titles = listOf("Все", "С балансом")
            val pagerState = rememberPagerState(pageCount = { titles.size })
            CustomTabRow(titles = titles, pagerState = pagerState)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val list =
                    when (page) {
                        0 -> addressWithTokensArchival
                        else -> addressesWithFunds
                    }

                if (list.isNotEmpty()) {
                    ArchivalAddressListFeature(
                        addresses = list,
                        tokenName = token.tokenName,
                        goToWalletAddress = { goToWalletAddress(it, token.tokenName) },
                    )
                } else {
                    val emptyMessage =
                        if (page == 0) {
                            "У вас пока нет архивных сот..."
                        } else {
                            "Нет архивных сот\nсо средствами"
                        }
                    Box(Modifier.padding(bottom = bottom.dp)) {
                        EmptyArchivalListFeature(emptyMessage)
                    }
                }
            }
        }
    }
}
