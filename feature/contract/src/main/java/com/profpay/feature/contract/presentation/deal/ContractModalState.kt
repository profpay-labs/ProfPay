package com.profpay.feature.contract.presentation.deal

import com.profpay.domain.contract.model.Deal

internal enum class SmartContractButtonType {
    ACCEPT,
    REJECT,
}

internal sealed interface ContractModalState {
    data object Hidden : ContractModalState

    data class Confirmation(val action: SmartContractButtonType, val deal: Deal) : ContractModalState

    data class Progress(val text: String) : ContractModalState

    data class ExpertAmounts(val deal: Deal) : ContractModalState
}
