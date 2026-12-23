package com.profpay.domain.backup

import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.local.CentralAddressLocal

interface BackupImportSession {
    val id: String
    val owner: Long
    val walletAddresses: List<String>

    suspend fun requireAccess()
    fun reserve(): CentralAddressLocal
    fun signBackup(message: ByteArray): String
    suspend fun prepare(address: String, indices: List<Int>): WalletAddressesData
    suspend fun validate(reserve: CentralAddressLocal?)
    suspend fun commit(reserve: CentralAddressLocal?, verified: UserProfile): Long
}
