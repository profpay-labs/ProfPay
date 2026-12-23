package com.profpay.feature.contract.presentation.deployment

internal data class EstimateResourcePriceResult(
    val commission: Long,
    val isLoading: Boolean = false,
)
