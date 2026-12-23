package com.profpay.feature.transfer.presentation.details.aml

import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlReport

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

sealed interface AmlFeeState {
    data object Loading : AmlFeeState
    data object Unavailable : AmlFeeState
    data class Ready(val quote: AmlPaymentQuote) : AmlFeeState
}
