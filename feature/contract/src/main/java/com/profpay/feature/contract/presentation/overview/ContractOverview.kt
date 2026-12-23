package com.profpay.feature.contract.presentation.overview

import java.math.BigDecimal

internal data class ContractOverview(
    val walletName: String = "",
    val activated: Boolean? = null,
    val address: String? = null,
    val balance: BigDecimal? = null,
    val openDeals: String? = null,
    val closedDeals: String? = null,
)
