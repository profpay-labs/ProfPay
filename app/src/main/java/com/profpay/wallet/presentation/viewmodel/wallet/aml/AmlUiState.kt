package com.profpay.wallet.presentation.viewmodel.wallet.aml

import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.wallet.model.Transaction
import com.profpay.wallet.security.WalletAmlAccess

internal data class AmlTransaction(
    val id: Long,
    val walletId: Long,
    val hash: String,
    val address: String,
    val token: String,
)

internal fun Transaction.amlTransaction(): AmlTransaction? =
    receiverAddressId?.let { AmlTransaction(id, walletId, txId, receiverAddress, tokenName) }

// Каждый показ карточки получает новый объект, даже при повторном открытии той же транзакции.
internal class AmlCard(
    val transaction: AmlTransaction,
    val access: WalletAmlAccess.Request,
)

internal data class AmlDetailsState(
    val card: AmlCard? = null,
    val report: AmlUiState = AmlUiState.Loading,
    val fee: AmlFeeState = AmlFeeState.Loading,
    val payment: AmlPaymentUiEvent = AmlPaymentUiEvent.Idle,
    val pdf: PdfDownloadUiEvent = PdfDownloadUiEvent.Idle,
)

sealed interface AmlUiState {
    data object Loading : AmlUiState
    data object Missing : AmlUiState
    data class Pending(val delayed: Boolean = false) : AmlUiState
    data object Failed : AmlUiState
    data object ReviewRequired : AmlUiState
    data class Success(
        val report: AmlReport,
        val refreshing: Boolean = false,
        val refreshFailed: Boolean = false,
    ) : AmlUiState
    data class Error(val message: String) : AmlUiState
}

internal val AmlUiState.canOrderAml: Boolean get() = this == AmlUiState.Missing || this == AmlUiState.Failed

internal fun AmlReport.toUiState(): AmlUiState = when {
    status == AmlStatus.PENDING -> AmlUiState.Pending(delayed)
    status == AmlStatus.ERROR -> AmlUiState.Failed
    status == AmlStatus.REVIEW_REQUIRED -> AmlUiState.ReviewRequired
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
