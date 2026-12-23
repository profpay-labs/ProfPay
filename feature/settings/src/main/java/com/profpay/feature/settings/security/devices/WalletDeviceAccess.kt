package com.profpay.feature.settings.security.devices

import android.content.ContentResolver
import android.net.Uri
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.exception.ApiException
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.repository.ProfileDeviceAccess
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.wallet.ActiveWalletManager
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class WalletDeviceAccess @Inject constructor(
    private val devices: ProfileProtectionRepository,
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

    internal data class Update(val status: DeviceStatus, val confirmed: Boolean, val refreshed: Boolean)

    internal class SessionEnded : Exception()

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

    internal suspend fun load(
        session: Session,
        shown: DeviceStatus?,
        acknowledge: String?,
    ): DeviceStatus? = authorized(session) { access ->
        if (acknowledge != null && (shown?.wallet != access.wallet || shown.alerts.none { it.id == acknowledge })) {
            return@authorized null
        }

        loadStatus(access, acknowledge)
    }

    internal fun canDecide(status: DeviceStatus, request: PendingProfileDevice, approve: Boolean): Boolean {
        // Запрос мог измениться между показом карточки и завершением свайпа.
        if (status.pendingDevices.singleOrNull { it.id == request.id } != request) return false

        return !approve || request.mergeToken == null || !request.mergeTarget.isNullOrBlank()
    }

    internal suspend fun decide(
        session: Session,
        shown: DeviceStatus,
        request: PendingProfileDevice,
        approve: Boolean,
    ): Update = authorized(session, expectedWallet = shown.wallet) { access ->
        check(canDecide(shown, request, approve))

        update(access, shown) {
            val protection = devices.decideDevice(access, request.id, approve, request.mergeToken)
            shown.copy(protection = protection, pendingDevices = shown.pendingDevices.filterNot { it.id == request.id })
        }
    }

    internal suspend fun register(
        session: Session,
        document: Document,
        shown: DeviceStatus,
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ): Update {
        try {
            if (session != document.granted || shown.wallet != document.wallet) throw SessionEnded()

            return authorized(session, expectedWallet = document.wallet) { access ->
                if (!document.takeForRegistration()) throw SessionEnded()

                val code = recoveryFile.save(resolver, uri, password) { requireCurrent(access) }
                requireCurrent(access)

                update(access, shown) {
                    val protection = devices.setRecoveryFile(access, code)
                    check(protection.enabled && protection.hasRecoveryFile)
                    shown.copy(protection = protection)
                }
            }
        } finally {
            password.fill('\u0000')
        }
    }

    private suspend fun update(
        access: ProfileDeviceAccess,
        fallback: DeviceStatus,
        mutate: suspend () -> DeviceStatus,
    ): Update {
        var confirmed = true
        val latest = try {
            mutate()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            requireCurrent(access)
            if (failure is ApiException && failure.errorCode in definitiveAccessErrors) throw failure

            confirmed = false
            fallback
        }

        // Пустой список запросов и наличие резервного файла не доказывают исход именно этой операции.
        requireCurrent(access)
        val refreshed = try {
            loadStatus(access)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            requireCurrent(access)
            null
        }

        return Update(refreshed ?: latest, confirmed, refreshed != null)
    }

    private suspend fun loadStatus(access: ProfileDeviceAccess, acknowledge: String? = null): DeviceStatus {
        val status = devices.load(access, acknowledge)
        check(status.wallet == access.wallet && status.devices.count { it.current } == 1)

        return status
    }

    private suspend fun <T> authorized(
        session: Session,
        expectedWallet: String? = null,
        action: suspend (ProfileDeviceAccess) -> T,
    ): T = coroutineScope {
        if (!isCurrent(session)) throw SessionEnded()

        val invalidation = launch(start = CoroutineStart.UNDISPATCHED) {
            sessions.first { !isCurrent(session) }
            throw SessionEnded()
        }

        try {
            val wallet = checkNotNull(auth.awaitWalletAddress(session.selection.walletId))
            if (expectedWallet != null && wallet != expectedWallet) throw SessionEnded()

            val access = ProfileDeviceAccess(wallet) { isCurrent(session) && auth.getWalletAddress() == wallet }
            requireCurrent(access)

            action(access).also { requireCurrent(access) }
        } finally {
            invalidation.cancel()
        }
    }

    private fun session(selection: ActiveWalletManager.Selection, unlock: AppLockManager.UnlockedSession?): Session? =
        unlock?.takeIf { selection.walletId > 0 }?.let { Session(selection, it) }

    private fun requireCurrent(access: ProfileDeviceAccess) {
        if (!access.isCurrent()) throw SessionEnded()
    }

    private companion object {
        val definitiveAccessErrors = setOf("PROFILE_FIRST_DEVICE_REQUIRED", "PROFILE_DEVICE_REQUIRED")
    }
}
