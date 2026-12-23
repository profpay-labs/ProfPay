package com.profpay.feature.transfer.authorization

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
    @ConsistentCopyVisibility
    data class Session internal constructor(
        private val selection: Selection,
        private val unlocked: UnlockedSession,
    ) {
        internal val walletId get() = selection.walletId
    }

    val sessions = combine(wallets.activeWalletSelection, lock.unlockedSession, ::session)

    fun current(): Session? = session(wallets.activeWalletSelection.value, lock.unlockedSession.value)

    fun forWallet(walletId: Long): TransferAuthorization? {
        val snapshot = current()?.takeIf { it.walletId == walletId } ?: return null

        return TransferAuthorization(walletId) { current() == snapshot }
    }

    private fun session(selection: Selection, unlocked: UnlockedSession?): Session? =
        unlocked?.takeIf { selection.walletId > 0 }?.let { Session(selection, it) }
}
