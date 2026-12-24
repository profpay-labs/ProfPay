package com.profpay.domain.wallet.repository

import com.profpay.domain.wallet.model.local.WalletAddressLocal

interface WalletAddressQueries {
    suspend fun isActivated(address: String): Boolean?
    suspend fun receiveAddress(addressId: Long): ReceiveAddress?
}

data class ReceiveAddress(val cell: WalletAddressLocal, val walletName: String?)
