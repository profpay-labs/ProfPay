package com.profpay.domain.wallet.usecase

import kotlinx.coroutines.flow.Flow

interface RevealWalletSeed {
    interface Access {
        val walletId: Long
    }

    val access: Flow<Access?>

    fun allows(access: Access): Boolean

    suspend operator fun invoke(access: Access): String?
}
