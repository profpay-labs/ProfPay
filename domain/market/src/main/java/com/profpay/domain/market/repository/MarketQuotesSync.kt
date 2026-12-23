package com.profpay.domain.market.repository

import kotlinx.coroutines.flow.StateFlow

interface MarketQuotesSync {
    val revision: StateFlow<Long>

    suspend fun refresh()
}
