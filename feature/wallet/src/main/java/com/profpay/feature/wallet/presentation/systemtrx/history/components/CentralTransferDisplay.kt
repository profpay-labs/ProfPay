package com.profpay.feature.wallet.presentation.systemtrx.history.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.ui.theme.greenColor
import java.math.BigInteger
import com.profpay.core.ui.R as UiR

internal fun BigInteger?.historyAmount(hidden: Boolean): String = when {
    hidden -> "••••• TRX"
    this == null -> "—"
    else -> when (signum()) {
        1 -> "+"
        -1 -> "−"
        else -> ""
    } + abs().toTokenAmount().feeAmount() + " TRX"
}

private fun TransactionSummary.displayAmount(address: String, hidden: Boolean): String {
    if (hidden) return "••••• TRX"

    return when {
        statusCode != TransactionStatusCode.SUCCESS || senderAddress == receiverAddress ->
            "${amount.toTokenAmount().feeAmount()} TRX"
        senderAddress == address -> (-amount).historyAmount(false)
        else -> amount.historyAmount(false)
    }
}

internal data class CentralTransferDisplay(
    val title: String,
    val route: String,
    val amount: String,
    val icon: Int,
    val tint: Color,
)

@Composable
internal fun TransactionSummary.display(address: String, hidden: Boolean): CentralTransferDisplay {
    val colors = MaterialTheme.colorScheme
    val self = senderAddress == receiverAddress
    val outgoing = senderAddress == address
    val other = if (outgoing) receiverAddress else senderAddress

    val status = when (statusCode) {
        TransactionStatusCode.PENDING -> stringResource(R.string.central_history_pending)
        TransactionStatusCode.FAILED -> stringResource(R.string.central_history_failed)
        TransactionStatusCode.UNKNOWN -> stringResource(R.string.central_history_unknown)
        TransactionStatusCode.SUCCESS -> null
    }

    val (icon, tint) = when {
        statusCode == TransactionStatusCode.FAILED -> UiR.drawable.pp_ui_close to colors.error
        status != null -> UiR.drawable.pp_ui_clock to colors.onSurfaceVariant
        self -> UiR.drawable.pp_ui_swap to colors.primary
        outgoing -> UiR.drawable.pp_ui_send to colors.primary
        else -> UiR.drawable.pp_ui_get to colors.greenColor
    }

    val amount = remember(this, address, hidden) { displayAmount(address, hidden) }
    val route = when {
        self -> stringResource(R.string.central_history_self)
        outgoing -> stringResource(R.string.central_history_to_address, formatAddress(other, 5))
        else -> stringResource(R.string.central_history_from_address, formatAddress(other, 5))
    }

    val title = when {
        self -> stringResource(R.string.central_history_self)
        outgoing -> stringResource(R.string.central_history_sent)
        else -> stringResource(R.string.central_history_received)
    }

    return CentralTransferDisplay(
        title = status ?: title,
        route = if (status == null) route else "$status · $route",
        amount = amount,
        icon = icon,
        tint = tint,
    )
}
