package com.profpay.data.user.repository

import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.domain.user.repository.ProfileDeviceAccess
import com.profpay.domain.user.usecase.ProfileDeviceWalletAccess
import javax.inject.Inject

internal class ProfileDeviceWalletAccessImpl @Inject constructor(
    private val auth: WalletAuthProvider,
) : ProfileDeviceWalletAccess {
    override suspend fun authorize(walletId: Long, isCurrent: () -> Boolean): ProfileDeviceAccess? {
        val wallet = auth.awaitWalletAddress(walletId) ?: return null

        return ProfileDeviceAccess(wallet) { isCurrent() && auth.getWalletAddress() == wallet }
    }
}
