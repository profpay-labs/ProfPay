package com.profpay.data.wallet.repository

import android.database.sqlite.SQLiteException
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.wallet.repository.ReceiveAddress
import com.profpay.domain.wallet.repository.WalletAddressQueries
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import javax.inject.Inject

class WalletAddressQueriesImpl @Inject constructor(
    private val addresses: AddressLocalRepository,
    private val wallets: WalletProfileLocalRepository,
    private val tron: TronAddressApi,
) : WalletAddressQueries {
    override suspend fun isActivated(address: String): Boolean? = try {
        tron.isAddressActivated(address)
    } catch (_: TronUnavailableException) {
        null
    }

    override suspend fun receiveAddress(addressId: Long): ReceiveAddress? {
        return try {
            val cell = addresses.getById(addressId) ?: return null
            if (!tron.isValidTronAddress(cell.address)) return null

            ReceiveAddress(cell, wallets.getNameById(cell.walletId))
        } catch (_: SQLiteException) {
            null
        }
    }
}
