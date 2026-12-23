package com.profpay.feature.home.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.wallet.presentation.ui.components.custom.PrismError

@Composable
fun WalletPartialAlert(
    status: WalletHistoryStatus,
    describe: (TransferOutcome) -> String,
    onAcknowledged: (String) -> Unit,
) {
    if (status.partial != null && status.requestId != null) {
        val requestId = requireNotNull(status.requestId)
        val message = describe(requireNotNull(status.partial))
        key(requestId) {
            PrismError(
                title = "Перевод выполнен частично",
                message = message,
                actionLabel = "Понятно",
                onAction = { onAcknowledged(requestId) },
                onDismiss = null,
            )
        }
    }
}
