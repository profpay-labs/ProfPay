package com.profpay.core.security.backup

import com.profpay.core.security.lock.WalletSession

fun interface ActiveWalletBackupSync {
    suspend fun observe(access: WalletSession)
}
