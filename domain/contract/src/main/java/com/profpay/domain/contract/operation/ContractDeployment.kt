package com.profpay.domain.contract.operation

import java.math.BigDecimal

interface ContractDeployment {
    suspend fun quote(): Result<Long>

    suspend fun check(commission: BigDecimal): ContractDeploymentResult
}

enum class ContractDeploymentResult {
    MISSING_ADDRESS,
    INSUFFICIENT_TRX,
    QUOTE_UNAVAILABLE,
    SUBMISSION_UNAVAILABLE,
}
