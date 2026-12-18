package com.profpay.domain.transfer.model

/**
 * Результат выполнения транзакции перевода.
 */
sealed class TransferUiResult {
    data class Success(val requestId: String) : TransferUiResult()

    data class Pending(val requestId: String) : TransferUiResult()

    data class Partial(val requestId: String, val transferConfirmed: Boolean) : TransferUiResult()

    data class Previous(val requestId: String, val state: TransferOutcome) : TransferUiResult()

    data class Failure(
        val error: Throwable,
    ) : TransferUiResult()
}

enum class TransferOutcome {
    PENDING, CONFIRMED, FAILED, ONLY_MAIN, ONLY_COMMISSION,
}
