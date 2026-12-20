package com.profpay.wallet.presentation.viewmodel.wallet.aml

import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus

sealed interface AmlUiState {
    data object Loading : AmlUiState
    data object Missing : AmlUiState
    data class Pending(val delayed: Boolean = false) : AmlUiState
    data object Failed : AmlUiState
    data class Success(
        val report: AmlReport,
        val refreshing: Boolean = false,
        val refreshFailed: Boolean = false,
    ) : AmlUiState
    data class Error(val message: String) : AmlUiState
}

internal fun AmlReport.toUiState(): AmlUiState = when {
    status == AmlStatus.PENDING -> AmlUiState.Pending(delayed)
    status == AmlStatus.ERROR -> AmlUiState.Failed
    amlId.isBlank() || riskScore !in 0.0..100.0 -> AmlUiState.Error("Не удалось загрузить оценку риска")
    else -> AmlUiState.Success(this)
}

sealed interface AmlFeeState {
    data object Loading : AmlFeeState
    data object Unavailable : AmlFeeState
    data class Ready(val quote: AmlPaymentQuote) : AmlFeeState
}

sealed interface AmlPaymentUiEvent {
    data object Idle : AmlPaymentUiEvent
    data object Loading : AmlPaymentUiEvent
    data class Success(val message: String) : AmlPaymentUiEvent
    data class Error(val title: String, val message: String) : AmlPaymentUiEvent
}

sealed interface PdfDownloadUiEvent {
    data object Idle : PdfDownloadUiEvent
    data object Loading : PdfDownloadUiEvent
    data class Success(val pdfBytes: ByteArray) : PdfDownloadUiEvent {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as Success
            return pdfBytes.contentEquals(other.pdfBytes)
        }
        override fun hashCode(): Int = pdfBytes.contentHashCode()
    }
    data class Error(val message: String) : PdfDownloadUiEvent
}
