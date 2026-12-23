package com.profpay.feature.settings.security.recovery

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.core.security.lock.DocumentAccessExpired
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.model.ProfileRestoreState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.ActiveWalletManager
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

class ProfileRecovery @Inject constructor(
    private val appState: AppStateRepository,
    private val restore: Synchronizer,
    private val file: ProfileRecoveryFile,
    private val network: NetworkMonitor,
    private val lock: AppLockManager,
    private val wallets: ActiveWalletManager,
    private val history: WalletHistorySync,
    internal val documentAccess: WalletDocumentAccess,
) {
    fun interface Synchronizer {
        suspend fun synchronize(session: UnlockedSession, recoveryCode: String?, force: Boolean)
    }

    private val phase = MutableStateFlow<ProfileRestoreState?>(null)
    val state = phase.asStateFlow()

    // Команда принимается только при свободном обработчике. Пароль не ждёт в очереди.
    private val requests = Channel<Request>(onUndeliveredElement = ::clearPassword)
    private var needsDeviceApproval = false
    private var syncedReserve: String? = null

    fun onAppStateLoaded(state: AppState) {
        when (state) {
            AppState.NeedsProfileRestore -> network.profilePending(true)
            AppState.NotRegistered -> network.profilePending(false)
            is AppState.Registered -> if (!state.hasWallets) network.profilePending(false)
        }
    }

    fun retryConnection() {
        network.recheck()
        if (!network.state.value.internet || lock.unlockedSession.value == null) return

        if (network.state.value.profilePending) {
            submit(Request.Retry, retryableStates)
        } else {
            history.requestBalanceRefresh(wallets.activeWalletId)
        }
    }

    internal fun documentUnavailable() {
        val current = phase.value
        if (current in fileStates) phase.compareAndSet(current, ProfileRestoreState.InvalidFile)
    }

    fun restoreFromFile(
        access: WalletDocumentAccess.Session,
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ) {
        if (!documentAccess.isCurrent(access)) {
            password.fill('\u0000')
            return
        }

        submit(Request.File(access, resolver, uri, password), fileStates)
    }

    private fun submit(request: Request, allowed: Set<ProfileRestoreState>) {
        val current = phase.value
        val available = lock.unlockedSession.value != null && network.state.value.internet

        if (available && current in allowed && phase.compareAndSet(current, ProfileRestoreState.Restoring)) {
            if (requests.trySend(request).isSuccess) return
            phase.compareAndSet(ProfileRestoreState.Restoring, current)
        }

        clearPassword(request)
    }

    suspend fun observe(app: Flow<AppState?>, onRestored: (AppState.Registered) -> Unit) {
        try {
            combine(lock.unlockedSession, app, network.isConnected) { session, state, online ->
                val hasWallets = state == AppState.NeedsProfileRestore || (state as? AppState.Registered)?.hasWallets == true
                session?.takeIf { hasWallets }?.let { Connection(it, online) }
            }.distinctUntilChanged().collectLatest { connection ->
                val pending = network.state.value.profilePending
                phase.value = when {
                    connection == null || !pending -> null
                    connection.online -> ProfileRestoreState.Restoring
                    else -> ProfileRestoreState.Offline
                }

                if (connection?.online == true) observeOnline(connection.session, onRestored)
            }
        } finally {
            requests.cancel()
        }
    }

    private suspend fun observeOnline(session: UnlockedSession, onRestored: (AppState.Registered) -> Unit): Unit =
        coroutineScope {
            val reserves = Channel<String?>(Channel.CONFLATED)
            launch {
                history.reserveAddress.distinctUntilChanged().collect { reserves.send(it) }
            }

            var reserve: String? = null
            while (true) {
                select<Unit> {
                    requests.onReceive { request ->
                        when (request) {
                            Request.Retry -> attempt(session, reserve, onRestored)
                            is Request.File -> restoreFromFile(request, session, reserve, onRestored)
                        }
                    }

                    reserves.onReceive { address ->
                        reserve = address
                        attempt(session, reserve, onRestored)
                    }
                }
            }
        }

    private suspend fun restoreFromFile(
        request: Request.File,
        session: UnlockedSession,
        reserve: String?,
        onRestored: (AppState.Registered) -> Unit,
    ) {
        try {
            if (request.access.unlock !== session) throw DocumentAccessExpired()

            documentAccess.whileCurrent(request.access) {
                val code = try {
                    file.open(request.resolver, request.uri, request.password)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    documentAccess.requireCurrent(request.access)
                    phase.value = ProfileRestoreState.InvalidFile
                    return@whileCurrent
                }

                documentAccess.requireCurrent(request.access)
                attempt(session, reserve, onRestored, recoveryCode = code)
            }
        } catch (_: DocumentAccessExpired) {
            phase.compareAndSet(ProfileRestoreState.Restoring, ProfileRestoreState.DeviceApproval)
        } finally {
            clearPassword(request)
        }
    }

    private suspend fun attempt(
        session: UnlockedSession,
        reserve: String?,
        onRestored: (AppState.Registered) -> Unit,
        recoveryCode: String? = null,
    ) {
        ensureSession(session)
        val pending = network.state.value.profilePending
        if (pending) phase.value = ProfileRestoreState.Restoring

        // Код из файла отправляем один раз. После сбоя обычная проверка сверит состояние профиля.
        val attempts = if (recoveryCode == null) 3 else 1
        repeat(attempts) { index ->
            val registered = try {
                ensureSession(session)
                restore.synchronize(session, recoveryCode, force = needsDeviceApproval || recoveryCode != null)

                ensureSession(session)
                needsDeviceApproval = false

                if (pending) appState.getAppState() as? AppState.Registered else null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (required: ProfileAccessRequired) {
                ensureSession(session)
                showAdmission(required.admission)
                return
            } catch (error: Exception) {
                ensureSession(session)
                val detail = if (error is ApiException) "HTTP ${error.httpCode}" else error.javaClass.simpleName
                Log.w("ProfileRestore", "Profile restore failed: $detail")

                if (index + 1 < attempts) delay(2_000L * (index + 1))
                return@repeat
            }

            ensureSession(session)
            if (pending) {
                if (registered?.hasWallets != true) {
                    phase.value = ProfileRestoreState.Failed
                    return
                }

                phase.value = ProfileRestoreState.Restored
                network.profilePending(false)
                onRestored(registered)
            }

            if (pending || reserve != null && reserve != syncedReserve) {
                if (history.requestBalanceRefresh(wallets.activeWalletId)) syncedReserve = reserve
            }

            return
        }

        if (pending) phase.value = ProfileRestoreState.Failed
    }

    private suspend fun ensureSession(session: UnlockedSession) {
        currentCoroutineContext().ensureActive()
        if (lock.unlockedSession.value !== session) {
            throw CancellationException("Profile recovery interrupted")
        }
    }

    private fun showAdmission(admission: RestoreAdmission) {
        needsDeviceApproval = true
        network.profilePending(true)
        phase.value = when (admission) {
            RestoreAdmission.Waiting -> ProfileRestoreState.DeviceApproval
            RestoreAdmission.Denied -> ProfileRestoreState.DeviceDenied
            RestoreAdmission.InvalidRecoveryFile -> ProfileRestoreState.InvalidFile
            RestoreAdmission.Allowed -> ProfileRestoreState.Failed
        }
    }

    private fun clearPassword(request: Request) {
        if (request is Request.File) request.password.fill('\u0000')
    }

    private data class Connection(val session: UnlockedSession, val online: Boolean)

    private sealed interface Request {
        data object Retry : Request
        class File(
            val access: WalletDocumentAccess.Session,
            val resolver: ContentResolver,
            val uri: Uri,
            val password: CharArray,
        ) : Request
    }

    private companion object {
        val fileStates = setOf(ProfileRestoreState.DeviceApproval, ProfileRestoreState.InvalidFile)
        val retryableStates = fileStates + setOf(ProfileRestoreState.Failed, ProfileRestoreState.DeviceDenied)
    }
}
