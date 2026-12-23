package com.profpay.feature.wallet.presentation.systemtrx.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.systemtrx.history.components.CentralAddressBalance
import com.profpay.feature.wallet.presentation.systemtrx.history.components.CentralHistoryList
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard

@Composable
fun CentralHistoryScreen(
    history: CentralHistory?,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    initialTransactionId: Long? = null,
    header: @Composable (showNetwork: Boolean) -> Unit,
) {
    var hidden by rememberSaveable { mutableStateOf(false) }

    Column(modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val networkFits = this.maxWidth >= 160.dp + with(LocalDensity.current) { 195.sp.toDp() }
            header(networkFits)
        }

        CentralAddressBalance(
            balanceSun = history?.balanceSun,
            hidden = hidden,
            onToggle = { hidden = !hidden },
            modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).fillMaxWidth(),
        )

        CustomBottomCard(
            modifier = Modifier.weight(1f),
            bottomPadding = if (history?.days.isNullOrEmpty()) bottomPadding.value else 0f,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                history == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                history.days.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.wallet_address_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> key(history.address) {
                    CentralHistoryList(
                        history = history,
                        hidden = hidden,
                        bottomPadding = bottomPadding,
                        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize(),
                        initialTransactionId = initialTransactionId,
                    )
                }
            }
        }
    }
}
