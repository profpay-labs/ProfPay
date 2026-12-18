package com.profpay.wallet.presentation.viewmodel.dto.transfer

import com.profpay.domain.transfer.model.TransferOutcome

/**
 * Унифицированное UI-событие для операций перевода.
 * Используется во всех ViewModel, связанных с отправкой транзакций.
 *
 * События (в отличие от State) — одноразовые: показали snackbar/dialog и сбросили в Idle.
 */
sealed class TransferUiEvent {
    /** Начальное/сброшенное состояние */
    data object Idle : TransferUiEvent()

    /** Транзакция в процессе отправки */
    data object Loading : TransferUiEvent()

    /** Транзакция успешно отправлена */
    data class Success(val requestId: String) : TransferUiEvent()

    // Сверка может вернуть уже известный итог. Его нельзя выдавать за новую отправку.
    data class Pending(
        val message: String,
        val previousRequestId: String? = null,
        val outcome: TransferOutcome = TransferOutcome.PENDING,
    ) : TransferUiEvent()

    /** Ошибка при отправке */
    data class Error(
        val title: String,
        val message: String,
        val feeAddress: String? = null,
    ) : TransferUiEvent()

    val acknowledgementId: String?
        get() = when (this) {
            is Success -> requestId
            is Pending -> previousRequestId
            else -> null
        }

    /** Проверка: является ли событие терминальным (требует обработки UI) */
    val isTerminal: Boolean
        get() = this is Success || this is Error
}
