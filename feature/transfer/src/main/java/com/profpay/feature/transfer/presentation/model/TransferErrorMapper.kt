package com.profpay.feature.transfer.presentation.model

import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable.Reason
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount

/**
 * Маппинг domain-ошибок трансфера в UI-текст.
 * UI-тексты живут в presentation-слое, НЕ в domain.
 */
object TransferErrorMapper {

    fun toPendingEvent(result: TransferUiResult.Pending): TransferUiEvent.Pending =
        TransferUiEvent.Pending("Заявка ${result.requestId} ожидает подтверждения. Не отправляйте перевод повторно.")

    fun toPendingEvent(result: TransferUiResult.Partial): TransferUiEvent.Pending {
        val resultMessage = if (result.transferConfirmed) {
            "Перевод подтверждён, комиссия не прошла."
        } else {
            "Комиссия подтверждена, перевод не прошёл."
        }
        return TransferUiEvent.Pending(
            message = "$resultMessage Заявка ${result.requestId}.",
            outcome = if (result.transferConfirmed) TransferOutcome.ONLY_MAIN else TransferOutcome.ONLY_COMMISSION,
        )
    }

    fun previous(state: TransferOutcome, requestId: String? = null): TransferUiEvent.Pending {
        val message = when (state) {
            TransferOutcome.PENDING -> "Проверяем перевод. Повторно отправлять деньги не нужно."
            TransferOutcome.CONFIRMED -> "Этот перевод уже подтверждён. Деньги повторно не отправлены."
            TransferOutcome.FAILED -> "Предыдущий перевод не выполнен. Можно создать новый."
            TransferOutcome.ONLY_MAIN -> "Перевод прошёл, комиссия не списана. Не отправляйте деньги повторно."
            TransferOutcome.ONLY_COMMISSION -> "Списана только комиссия. Перевод не прошёл. Обратитесь в поддержку."
        }
        return TransferUiEvent.Pending(message, previousRequestId = requestId, outcome = state)
    }

    fun sendError(error: Throwable): TransferUiEvent.Error {
        val fee = error as? TransferError.InsufficientFeeBalance
        val required = fee?.required?.toBigDecimalOrNull()
        val message = if (required != null) {
            "Недостаточно TRX на балансе. Для оплаты комиссии нужно ${required.feeAmount()} TRX."
        } else {
            toUserMessage(error)
        }

        return TransferUiEvent.Error("Ошибка перевода", message, feeAddress = fee?.feeAddress)
    }

    fun toUserMessage(error: Throwable): String = when (error) {
        is TransferError.WalletUnavailable -> "Откройте кошелёк отправителя и повторите попытку."
        TransferError.ConfirmationExpired -> "Сессия изменилась. Проверьте сумму и подтвердите перевод заново."
        is TransferError.TokenNotFound -> "Токен не найден"
        is TransferError.SenderAddressNotFound -> "Адрес отправителя не найден"
        is TransferError.AddressNotActivated ->
            "Для активации необходимо перейти в «Системный TRX»"
        is TransferError.InsufficientFeeBalance ->
            "Недостаточно средств для комиссии.\nАдрес: ${error.feeAddress}"
        is TransferError.AmountExceedsBalance ->
            "Сумма транзакции превышает доступную"
        is TransferError.InsufficientBalanceWithCommission ->
            "Недостаточно средств с учётом комиссии"
        is TransferError.ValidationError -> error.reason
        is TransferError.InvalidCommission ->
            "Комиссия должна быть больше 0"
        is TransferError.FeeAddressUnavailable ->
            "Не удалось получить адрес для комиссии"
        is TransferError.FeeConfigurationUnavailable -> when (error.reason) {
            Reason.CONNECTION -> "Не удалось загрузить настройки комиссии. Проверьте подключение и повторите попытку."
            Reason.MISSING -> "Комиссия пока не настроена. Попробуйте позже."
            Reason.UNAVAILABLE -> "Настройки комиссии временно недоступны. Попробуйте позже."
        }
        is TransferError.ServerError ->
            "Ошибка сервера при отправке"
        is TransferError.TransferRejected ->
            "Перевод не выполнен. Заявка ${error.requestId}."
        is TransferError.PreparationFailed ->
            "Не удалось подготовить перевод. Заявка не отправлена"
        is TransferError.PreparationTimedOut ->
            "Подготовка перевода заняла слишком много времени. Заявка не отправлена"
        is TransferError.NetworkError ->
            "Ошибка сети. Проверьте подключение"
        is TransferError.Unknown ->
            error.cause?.message ?: "Неизвестная ошибка"
        else -> error.message ?: "Неизвестная ошибка"
    }
}
