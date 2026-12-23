package com.profpay.feature.transfer.presentation.send.review

import androidx.annotation.StringRes
import com.profpay.core.ui.components.sot.PrismIcon
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.feature.transfer.R
import com.profpay.feature.transfer.presentation.model.TransferUiEvent

data class TransferResult(
    val icon: PrismIcon,
    @StringRes val title: Int,
    val message: String?,
    @StringRes val action: Int,
    @StringRes val messageRes: Int? = null,
)

fun TransferUiEvent.resultForSheet(): TransferResult? = when (this) {
    TransferUiEvent.Idle, TransferUiEvent.Loading -> null

    is TransferUiEvent.Success -> TransferResult(
        icon = PrismIcon.Check,
        title = R.string.transfer_success,
        message = null,
        action = R.string.transfer_done,
    )

    is TransferUiEvent.Error -> TransferResult(
        icon = PrismIcon.Cross,
        title = R.string.transfer_not_sent,
        message = message,
        action = R.string.transfer_return_to_send,
    )

    is TransferUiEvent.Pending -> when (outcome) {
        TransferOutcome.PENDING -> TransferResult(
            icon = PrismIcon.Clock,
            title = R.string.transfer_pending,
            message = null,
            messageRes = R.string.transfer_pending_message,
            action = R.string.transfer_understood,
        )

        TransferOutcome.CONFIRMED -> TransferResult(
            icon = PrismIcon.Check,
            title = R.string.transfer_already_confirmed,
            message = message,
            action = R.string.transfer_done,
        )

        TransferOutcome.FAILED -> TransferResult(
            icon = PrismIcon.Cross,
            title = R.string.transfer_failed,
            message = message,
            action = R.string.transfer_return_to_send,
        )

        TransferOutcome.ONLY_MAIN, TransferOutcome.ONLY_COMMISSION -> TransferResult(
            icon = PrismIcon.Clock,
            title = R.string.transfer_partial,
            message = message,
            action = R.string.transfer_understood,
        )
    }
}
