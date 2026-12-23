package com.profpay.domain.contract.operation

import com.profpay.domain.contract.model.Deal
import java.math.BigInteger

interface DealOperations {
    suspend fun complete(deal: Deal): DealOperationResult

    suspend fun reject(deal: Deal): DealOperationResult

    suspend fun setExpertDecision(deal: Deal, seller: BigInteger, buyer: BigInteger): DealOperationResult
}

enum class DealOperationResult {
    ACCEPTED,
    EXPERT_AMOUNTS_REQUIRED,
    INVALID_AMOUNTS,
    INVALID_STATE,
    ESTIMATE_UNAVAILABLE,
    SUBMISSION_UNAVAILABLE,
    RESPONSE_UNCONFIRMED,
}
