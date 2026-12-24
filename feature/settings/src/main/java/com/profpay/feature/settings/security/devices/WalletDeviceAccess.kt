package com.profpay.feature.settings.security.devices

import android.content.ContentResolver
import android.net.Uri
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.usecase.ProfileDeviceOperations
import com.profpay.domain.wallet.ActiveWalletManager
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

internal class WalletDeviceAccess @Inject constructor(
    private val operations: ProfileDeviceOperations,
    private val wallets: ActiveWalletManager,
    private val auth: WalletAuthProvider,
    private val lock: AppLockManager,
    private val recoveryFile: ProfileRecoveryFile,
    private val documentAccess: WalletDocumentAccess,
) {
    internal data class Session(
        val selection: ActiveWalletManager.Selection,
        val unlock: AppLockManager.UnlockedSession,
    )

    internal class Document(val request: WalletDocumentAccess.Request, val wallet: String) {
        var granted: Session? = null
            private set

        fun authorize(session: Session): Session = session.also { granted = it }

        private val submitted = AtomicBoolean()

        fun takeForRegistration(): Boolean = submitted.compareAndSet(false, true)
    }

    internal val sessions = combine(wallets.activeWalletSelection, lock.unlockedSession, ::session)

    internal fun currentSession(): Session? = session(wallets.activeWalletSelection.value, lock.unlockedSession.value)

    internal fun isCurrent(session: Session): Boolean = currentSession() == session

    internal fun prepareDocument(session: Session, wallet: String, elapsedMillis: Long): Document? {
        if (!isCurrent(session) || auth.getWalletAddress() != wallet) return null

        val origin = WalletDocumentAccess.Session(session.selection, session.unlock)
        return documentAccess.begin(origin, elapsedMillis)?.let { Document(it, wallet) }
    }

    internal fun documentReturned(document: Document) = documentAccess.returned(document.request)

    internal fun cancelDocument(document: Document) = documentAccess.cancel(document.request)

    internal suspend fun awaitDocumentSession(document: Document): Session {
        val access = documentAccess.awaitSession(document.request)
        return document.authorize(Session(access.selection, access.unlock))
    }

    internal suspend fun load(session: Session, shown: DeviceStatus?, acknowledge: String?): DeviceStatus? =
        operations.load(operationSession(session), shown, acknowledge)

    internal fun canDecide(status: DeviceStatus, request: PendingProfileDevice, approve: Boolean): Boolean =
        operations.canDecide(status, request, approve)

    internal suspend fun decide(
        session: Session,
        shown: DeviceStatus,
        request: PendingProfileDevice,
        approve: Boolean,
    ): ProfileDeviceOperations.Update = operations.decide(operationSession(session), shown, request, approve)

    internal suspend fun register(
        session: Session,
        document: Document,
        shown: DeviceStatus,
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ): ProfileDeviceOperations.Update {
        try {
            if (session != document.granted || shown.wallet != document.wallet) throw ProfileDeviceOperations.SessionEnded()

            return operations.register(operationSession(session), shown) { requireCurrent ->
                if (!document.takeForRegistration()) throw ProfileDeviceOperations.SessionEnded()

                recoveryFile.save(resolver, uri, password, requireCurrent)
            }
        } finally {
            password.fill('\u0000')
        }
    }

    private fun operationSession(session: Session) = ProfileDeviceOperations.Session(
        walletId = session.selection.walletId,
        invalidations = sessions.filter { it != session }.map { Unit },
        isCurrent = { isCurrent(session) },
    )

    private fun session(selection: ActiveWalletManager.Selection, unlock: AppLockManager.UnlockedSession?): Session? =
        unlock?.takeIf { selection.walletId > 0 }?.let { Session(selection, it) }
}
