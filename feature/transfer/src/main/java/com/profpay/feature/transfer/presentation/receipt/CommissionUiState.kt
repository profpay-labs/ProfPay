package com.profpay.feature.transfer.presentation.receipt

import com.profpay.domain.transfer.model.EstimateCommissionResult

sealed class CommissionUiState {
    data object Loading : CommissionUiState()
    data class Success(val result: EstimateCommissionResult) : CommissionUiState()
    data class Error(val message: String) : CommissionUiState()

    val resultOrNull: EstimateCommissionResult?
        get() = (this as? Success)?.result
}
