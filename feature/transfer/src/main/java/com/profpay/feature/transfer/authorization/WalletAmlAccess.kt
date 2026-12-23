package com.profpay.feature.transfer.authorization

import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.ActiveWalletManager.Selection
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class WalletAmlAccess @Inject constructor(
    private val wallets: ActiveWalletManager,
    private val lock: AppLockManager,
    private val auth: WalletAuthProvider,
    private val profiles: ProfileLocalRepository,
) {
    data class Session(val selection: Selection, val unlock: UnlockedSession)

    val sessions = combine(wallets.activeWalletSelection, lock.unlockedSession, ::session)

    fun begin(walletId: Long): Request? {
        val session = current()?.takeIf { it.selection.walletId == walletId } ?: return null

        return Request(session)
    }

    private fun current() = session(wallets.activeWalletSelection.value, lock.unlockedSession.value)

    private fun session(selection: Selection, unlock: UnlockedSession?) =
        unlock?.takeIf { selection.walletId > 0 }?.let { Session(selection, it) }

    inner class Request(private val session: Session) {
        private val binding = Mutex()

        @Volatile
        private var authorization: AmlRequestAuthorization? = null

        fun isCurrent(): Boolean = current() == session &&
            authorization?.let { auth.getWalletAddress() == it.walletAddress } != false

        suspend fun authorize(isCardCurrent: () -> Boolean): AmlRequestAuthorization = binding.withLock {
            if (!isCardCurrent() || !isCurrent()) throw CancellationException("AML card is no longer active")
            authorization?.let { return@withLock it }

            val root = checkNotNull(auth.awaitWalletAddress(session.selection.walletId))
            val userId = profiles.getUserId()
            val bound = AmlRequestAuthorization(userId, root) {
                isCardCurrent() && isCurrent() && auth.getWalletAddress() == root
            }

            if (!bound.isCurrent()) throw CancellationException("AML card is no longer active")

            authorization = bound
            bound
        }
    }
}
