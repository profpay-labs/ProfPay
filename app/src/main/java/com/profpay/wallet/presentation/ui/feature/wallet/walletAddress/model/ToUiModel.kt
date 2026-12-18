package com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model

import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotTitle
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

internal fun TransactionSummary.toUiModel(
    cell: WalletAddressLocal,
    cells: Map<String, WalletAddressLocal>,
): CardTransactionUiModel {
    val received = receiverAddress == cell.address
    val sent = senderAddress == cell.address
    val own = type == TransactionType.BETWEEN_YOURSELF
    val completed = statusCode == TransactionStatusCode.SUCCESS

    val title = when (statusCode) {
        TransactionStatusCode.PENDING -> "В обработке"
        TransactionStatusCode.FAILED -> "Ошибка"
        TransactionStatusCode.UNKNOWN -> "Статус неизвестен"
        TransactionStatusCode.SUCCESS -> when (type) {
            TransactionType.SEND -> "Отправлено"
            TransactionType.RECEIVE -> "Получено"
            TransactionType.BETWEEN_YOURSELF -> "Между своими"
            TransactionType.TRIGGER_SMART_CONTRACT -> "Вызов контракта"
            TransactionType.CENTRAL_ADDRESS -> "Центральный адрес"
            TransactionType.UNKNOWN -> "Операция"
        }
    }

    fun label(address: String) = cells[address]?.sotTitle ?: formatAddress(address, 5)

    val route = when {
        own -> "${label(senderAddress)} → ${label(receiverAddress)}"
        received -> "От ${formatAddress(senderAddress, 5)}"
        else -> "На ${formatAddress(receiverAddress, 5)}"
    }

    val sign = when {
        !completed || received == sent -> ""
        received -> "+"
        else -> "−"
    }

    return CardTransactionUiModel(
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
