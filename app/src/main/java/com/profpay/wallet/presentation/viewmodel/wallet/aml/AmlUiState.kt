package com.profpay.wallet.presentation.viewmodel.wallet.aml

import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus

sealed interface AmlUiState {
    data object Loading : AmlUiState
    data object Missing : AmlUiState
    data object Pending : AmlUiState
    data object Failed : AmlUiState
    data class Success(val report: AmlReport, val renewing: Boolean = false) : AmlUiState
    data class Error(val message: String) : AmlUiState
}

internal fun AmlReport.toUiState(paymentPending: Boolean): AmlUiState = when {
    status == AmlStatus.PENDING -> AmlUiState.Pending
    status == AmlStatus.ERROR -> if (paymentPending) AmlUiState.Pending else AmlUiState.Failed
    amlId.isBlank() -> if (paymentPending) AmlUiState.Pending else AmlUiState.Missing
    riskScore !in 0.0..100.0 -> AmlUiState.Error("Не удалось определить уровень риска")
    else -> AmlUiState.Success(this, renewing = paymentPending)
}

sealed interface AmlFeeState {
    data object Loading : AmlFeeState
    data object Unavailable : AmlFeeState
    data class Ready(val sun: Long) : AmlFeeState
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
