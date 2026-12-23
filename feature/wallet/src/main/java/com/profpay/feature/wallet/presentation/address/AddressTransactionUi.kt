package com.profpay.feature.wallet.presentation.address

import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class AddressTransactionUi(
    val title: Int,
    val details: String,
    val amount: String,
    val time: String,
    val incoming: Boolean,
    val status: TransactionStatusCode,
    val betweenCells: Boolean,
    val showGeneralReceiveCard: Boolean,
)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

internal fun TransactionSummary.toAddressTransaction(
    cell: WalletAddressLocal,
    cells: Map<String, WalletAddressLocal>,
    sotTitle: (WalletAddressLocal) -> String,
    getString: (Int) -> String,
): AddressTransactionUi {
    val received = receiverAddress == cell.address
    val sent = senderAddress == cell.address
    val own = type == TransactionType.BETWEEN_YOURSELF
    val completed = statusCode == TransactionStatusCode.SUCCESS

    val title = when (statusCode) {
        TransactionStatusCode.PENDING -> R.string.wallet_address_history_pending
        TransactionStatusCode.FAILED -> R.string.wallet_address_history_failed
        TransactionStatusCode.UNKNOWN -> R.string.wallet_address_history_unknown_status
        TransactionStatusCode.SUCCESS -> when (type) {
            TransactionType.SEND -> R.string.wallet_address_history_sent
            TransactionType.RECEIVE -> R.string.wallet_address_history_received
            TransactionType.BETWEEN_YOURSELF -> R.string.wallet_address_history_own
            TransactionType.TRIGGER_SMART_CONTRACT -> R.string.wallet_address_history_contract
            TransactionType.CENTRAL_ADDRESS -> R.string.wallet_address_history_central
            TransactionType.UNKNOWN -> R.string.wallet_address_history_operation
        }
    }

    fun label(address: String) = cells[address]?.let(sotTitle) ?: formatAddress(address, 5)

    val route = when {
        own -> "${label(senderAddress)} → ${label(receiverAddress)}"
        received -> "${getString(R.string.wallet_address_history_from)} ${formatAddress(senderAddress, 5)}"
        else -> "${getString(R.string.wallet_address_history_to)} ${formatAddress(receiverAddress, 5)}"
    }

    val sign = when {
        !completed || received == sent -> ""
        received -> "+"
        else -> "−"
    }

    return AddressTransactionUi(
        title = title,
        details = route,
        amount = "$sign${amount.toTokenAmount().feeAmount()} $tokenName",
        time = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(timeFormat),
        incoming = received && !sent,
        status = statusCode,
        betweenCells = own,
        showGeneralReceiveCard = completed && received && walletId == cell.walletId && !cell.isGeneralAddress &&
            !isProcessed &&
            (type == TransactionType.RECEIVE || own),
    )
}
