package com.profpay.wallet.security

import android.os.SystemClock
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.DocumentReturn
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.ActiveWalletManager.Selection
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class DocumentAccessExpired : IllegalStateException()

internal class WalletDocumentAccess @Inject constructor(
    private val wallets: ActiveWalletManager,
    private val lock: AppLockManager,
) {
    data class Session(val selection: Selection, val unlock: UnlockedSession)

    class Request internal constructor(val origin: Session, internal val token: DocumentReturn) {
        internal var delivered = false
    }

    fun current(): Session? = lock.unlockedSession.value?.let {
        Session(wallets.activeWalletSelection.value, it)
    }

    fun isCurrent(session: Session): Boolean = current() == session

    fun requireCurrent(session: Session) {
        if (!isCurrent(session)) throw DocumentAccessExpired()
    }

    fun begin(origin: Session? = current(), elapsedMillis: Long = SystemClock.elapsedRealtime()): Request? {
        if (origin == null || !isCurrent(origin)) return null

        return lock.beginDocumentReturn(elapsedMillis)?.let { Request(origin, it) }
    }

    fun returned(request: Request): Boolean {
        if (wallets.activeWalletSelection.value !== request.origin.selection) {
            cancel(request)
            return false
        }

        if (!lock.documentReturned(request.token)) return false

        request.delivered = true
        return true
    }

    fun cancel(request: Request) = lock.cancelDocumentReturn(request.token)

    suspend fun awaitSession(request: Request): Session {
        if (!request.delivered) throw DocumentAccessExpired()

        val session = combine(
            wallets.activeWalletSelection,
            lock.unlockedSession,
            lock.pendingDocument,
        ) { selection, unlock, pending ->
            if (selection !== request.origin.selection) throw DocumentAccessExpired()

            // Возврат из этого проводника может открыть новую сессию. Обычная разблокировка права не возвращает.
            when {
                unlock != null && unlock.returnedDocument === request.token -> Session(selection, unlock)
                pending === request.token && unlock === request.origin.unlock -> request.origin
                pending === request.token && unlock == null -> null
                else -> throw DocumentAccessExpired()
            }
        }.filterNotNull().first()

        requireCurrent(session)
        cancel(request)
        return session
    }

    suspend fun awaitInvalidation(session: Session) {
        combine(wallets.activeWalletSelection, lock.unlockedSession) { selection, unlock ->
            selection !== session.selection || unlock !== session.unlock
        }.first { it }
    }

    suspend fun <T> whileCurrent(session: Session, action: suspend () -> T): T = coroutineScope {
        requireCurrent(session)
        val invalidation = launch(start = CoroutineStart.UNDISPATCHED) {
            awaitInvalidation(session)
            throw DocumentAccessExpired()
        }

        try {
            val result = action()
            requireCurrent(session)
            result
        } finally {
            invalidation.cancel()
        }
    }
}
