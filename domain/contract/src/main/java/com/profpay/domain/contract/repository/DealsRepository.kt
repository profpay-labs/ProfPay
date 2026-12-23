package com.profpay.domain.contract.repository

import com.profpay.domain.contract.model.Deal
import kotlinx.coroutines.flow.Flow

interface DealsRepository {
    val deals: Flow<List<Deal>>

    suspend fun refresh(): Result<Unit>
}
