package com.profpay.domain.wallet.usecase

import com.profpay.domain.user.repository.AddressForRestore
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal

interface ProfileOwnership {
    fun generateReserve(): CentralAddressLocal
    suspend fun walletAddress(row: WalletAddressLocal): AddressForRestore
    fun reserveAddress(reserve: CentralAddressLocal): AddressForRestore
    suspend fun signWallet(row: WalletAddressLocal, message: ByteArray): String
    fun signReserve(reserve: CentralAddressLocal, message: ByteArray): String
    fun signIncoming(entropy: ByteArray, index: Int, message: ByteArray): String
}
