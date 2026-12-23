package com.profpay.domain.wallet.usecase

import com.profpay.domain.wallet.model.local.WalletAddressLocal

fun interface ReplaceSot {
    enum class Outcome {
        Replaced,
        ChangedElsewhere,
        Unconfirmed,
    }

    suspend operator fun invoke(cell: WalletAddressLocal): Outcome
}
