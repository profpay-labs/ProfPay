package com.profpay.wallet.security

import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.ActiveWalletManager.Selection
import javax.inject.Inject
import kotlinx.coroutines.flow.combine

class TransferConfirmationAccess @Inject constructor(
    private val wallets: ActiveWalletManager,
    private val lock: AppLockManager,
) {
    internal data class Session(val selection: Selection, val unlocked: UnlockedSession)

    internal val sessions = combine(wallets.activeWalletSelection, lock.unlockedSession, ::session)

    internal fun current(): Session? = session(wallets.activeWalletSelection.value, lock.unlockedSession.value)

    internal fun forWallet(walletId: Long): TransferAuthorization? {
        val snapshot = current()?.takeIf { it.selection.walletId == walletId } ?: return null

        return TransferAuthorization(walletId) { current() == snapshot }
    }

    private fun session(selection: Selection, unlocked: UnlockedSession?): Session? =
        unlocked?.takeIf { selection.walletId > 0 }?.let { Session(selection, it) }
}
