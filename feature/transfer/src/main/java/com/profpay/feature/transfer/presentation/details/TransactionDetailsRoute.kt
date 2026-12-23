package com.profpay.feature.transfer.presentation.details

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.connection.LocalConnectionIndicator
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.layout.WalletItemStatus
import com.profpay.feature.transfer.presentation.details.aml.TransactionAmlRoute
import com.profpay.feature.transfer.presentation.details.aml.amlTransaction
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import kotlinx.coroutines.launch

@Composable
fun TransactionDetailsRoute(
    transactionId: Long?,
    focusAml: Boolean,
    goToBack: () -> Unit,
    viewModel: TXDetailsViewModel = hiltViewModel<TXDetailsViewModel, TXDetailsViewModel.Factory>(
        creationCallback = { it.create(transactionId, focusAml) },
    ),
) {
    val details = viewModel.state.collectAsStateWithLifecycle().value

    if (details !is TransactionDetailsState.Ready) {
        WalletItemStatus(
            title = "Детали перевода",
            unavailableMessage = "Перевод недоступен. Откройте его из истории.",
            loading = details == TransactionDetailsState.Loading,
            onBack = goToBack,
        )
        return
    }

    val tx = details.transaction
    val messages = rememberWalletMessages()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    CustomScaffoldWallet(
        messages = messages,
        headerHeight = 310.dp,
    ) { bottomPadding ->
        TransactionDetailsScreen(
            tx = tx,
            walletName = details.walletName,
            trxRate = details.trxRate,
            bottomPadding = bottomPadding.dp,
            onBack = goToBack,
            hasConnectionIssue = LocalConnectionIndicator.current != null,
            connectionIndicator = { ConnectionCapsule(it, compact = true) },
            notice = { SuccessCapsuleSpace() },
            onCopy = { value ->
                scope.launch {
                    val confirmation = if (value == tx.txId) "Хеш скопирован" else "Адрес скопирован"
                    messages.copy(clipboard, ClipData.newPlainText("ProfPay", value), confirmation)
                }
            },
            onExplore = { url ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: ActivityNotFoundException) {
                    messages.signal("Tronscan", "Не найден браузер")
                }
            },
            focusAml = viewModel.focusAml,
            aml = {
                tx.amlTransaction()?.let { target ->
                    TransactionAmlRoute(target, details.walletName, messages)
                }
            },
        )
    }
}
