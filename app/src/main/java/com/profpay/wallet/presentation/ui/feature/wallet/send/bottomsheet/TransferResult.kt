package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent

internal data class TransferResult(
    val icon: PrismIcon,
    val title: String,
    val message: String?,
    val action: String,
)

internal fun TransferUiEvent.resultForSheet(): TransferResult? = when (this) {
    TransferUiEvent.Idle, TransferUiEvent.Loading -> null

    is TransferUiEvent.Success -> TransferResult(
        icon = PrismIcon.Check,
        title = "Перевод выполнен",
        message = null,
        action = "Готово",
    )

    is TransferUiEvent.Error -> TransferResult(
        icon = PrismIcon.Cross,
        title = "Перевод не отправлен",
        message = message,
        action = "Вернуться к переводу",
    )

    is TransferUiEvent.Pending -> when (outcome) {
        TransferOutcome.PENDING -> TransferResult(
            icon = PrismIcon.Clock,
            title = "Ждём подтверждения",
            message = "Ответ от сети пока не пришёл.\nНе отправляйте перевод повторно.",
            action = "Понятно",
        )

        TransferOutcome.CONFIRMED -> TransferResult(
            icon = PrismIcon.Check,
            title = "Перевод уже выполнен",
            message = message,
            action = "Готово",
        )

        TransferOutcome.FAILED -> TransferResult(
            icon = PrismIcon.Cross,
            title = "Перевод не выполнен",
            message = message,
            action = "Вернуться к переводу",
        )

        TransferOutcome.ONLY_MAIN, TransferOutcome.ONLY_COMMISSION -> TransferResult(
            icon = PrismIcon.Clock,
            title = "Частичное выполнение",
            message = message,
            action = "Понятно",
        )
    }
}
