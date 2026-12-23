package com.profpay.domain.security.repository

fun interface WalletBackgroundAccess {
    fun canSync(): Boolean
}
