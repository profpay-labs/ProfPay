package com.profpay.domain.contract.operation

import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import javax.inject.Inject

class RecordContractDeployment @Inject constructor(
    private val contracts: SmartContractLocalRepository,
) {
    suspend operator fun invoke(contractAddress: String, ownerAddress: String) {
        if (contracts.get() != null) {
            contracts.restore(contractAddress)
            return
        }

        contracts.insert(
            SmartContractLocal(
                contractAddress = contractAddress,
                ownerAddress = ownerAddress,
            ),
        )
    }
}
