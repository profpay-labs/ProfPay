package com.profpay.domain.contract.repository

import com.profpay.domain.contract.model.local.SmartContractLocal
import java.math.BigDecimal

interface ContractOverviewReader {
    suspend fun isWalletActivated(address: String): Boolean?
    suspend fun balance(address: String): BigDecimal?
    suspend fun counts(contract: SmartContractLocal): ContractDealCounts?
}

data class ContractDealCounts(val open: String, val closed: String)
