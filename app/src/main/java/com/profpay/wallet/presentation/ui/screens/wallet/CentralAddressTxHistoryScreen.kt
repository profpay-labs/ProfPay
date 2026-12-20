package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.feature.wallet.transaction.CentralHistoryList
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.CentralAddressBalance
import com.profpay.wallet.presentation.viewmodel.wallet.transaction.CentralAddressTxHistoryViewModel
import com.profpay.wallet.presentation.viewmodel.wallet.transaction.CentralHistory

@Composable
fun CentralAddressTxHistoryScreen(
    goToBack: () -> Unit,
    viewModel: CentralAddressTxHistoryViewModel = hiltViewModel(),
    initialTransactionId: Long? = null,
) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    CentralAddressContent(history, goToBack, initialTransactionId = initialTransactionId)
}

@Composable
internal fun CentralAddressContent(
    history: CentralHistory?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialTransactionId: Long? = null,
) {
    var hidden by rememberSaveable { mutableStateOf(false) }

    CustomScaffoldWallet(modifier, headerHeight = 250.dp) { bottom ->
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val networkFits = maxWidth >= 160.dp + with(LocalDensity.current) { 195.sp.toDp() }
            CustomTopAppBar(title = "Центральный адрес", goToBack = onBack, showNetwork = networkFits)
        }

        CentralAddressBalance(
            balanceSun = history?.balanceSun,
            hidden = hidden,
            onToggle = { hidden = !hidden },
            modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).fillMaxWidth(),
        )

        CustomBottomCard(
            modifier = Modifier.weight(1f),
            bottomPadding = if (history?.days.isNullOrEmpty()) bottom else 0f,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                history == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                history.days.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Операций пока нет", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> key(history.address) {
                    CentralHistoryList(
                        history,
                        hidden,
                        Modifier.widthIn(max = 560.dp).fillMaxSize(),
                        initialTransactionId,
                    )
                }
            }
        }
    }
}
