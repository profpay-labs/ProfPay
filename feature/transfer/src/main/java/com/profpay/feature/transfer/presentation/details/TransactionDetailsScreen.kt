package com.profpay.feature.transfer.presentation.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.Transaction
import com.profpay.feature.transfer.presentation.details.components.TransactionHeader
import com.profpay.feature.transfer.presentation.details.components.TransactionRoute
import com.profpay.feature.transfer.presentation.details.components.TransactionTitle

@Composable
fun TransactionDetailsScreen(
    tx: Transaction,
    walletName: String?,
    trxRate: Double,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onExplore: (String) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    focusAml: Boolean = false,
    hasConnectionIssue: Boolean = false,
    connectionIndicator: @Composable (Modifier) -> Unit = {},
    notice: @Composable () -> Unit = {},
    aml: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        TransactionTitle(onBack, hasConnectionIssue, connectionIndicator)
        notice()

        val background = MaterialTheme.colorScheme.background

        val scroll = rememberScrollState()
        var focusPending by rememberSaveable(tx.id) { mutableStateOf(focusAml) }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = this.maxHeight),
            ) {
                TransactionHeader(tx, trxRate)

                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(background, RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp))
                        .padding(start = 15.dp, end = 15.dp, top = 16.dp, bottom = 20.dp + bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TransactionRoute(tx, walletName, onCopy, onExplore)
                    if (tx.receiverAddressId != null) {
                        val requester = remember { BringIntoViewRequester() }
                        Box(Modifier.bringIntoViewRequester(requester)) { aml() }

                        if (focusPending) {
                            LaunchedEffect(requester) {
                                withFrameNanos { }
                                requester.bringIntoView()
                                focusPending = false
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f).fillMaxWidth().background(background))
            }
        }
    }
}
