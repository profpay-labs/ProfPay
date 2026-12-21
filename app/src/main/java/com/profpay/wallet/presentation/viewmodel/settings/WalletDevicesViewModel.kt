package com.profpay.wallet.presentation.viewmodel.settings

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.security.ProfileRecoveryFile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

internal enum class DeviceFeedback {
    LoginAllowed,
    LoginDenied,
    MergeAllowed,
    MergeDenied,
    LoginRecognized,
    DecisionUnconfirmed,
}

internal data class DevicesState(
    val status: DeviceStatus? = null,
    val busy: Boolean = false,
    val error: Boolean = false,
    val feedback: DeviceFeedback? = null,
)

@HiltViewModel
class WalletDevicesViewModel @Inject constructor(
    private val devices: ProfileProtectionRepository,
    private val wallets: ActiveWalletManager,
    private val auth: WalletAuthProvider,
    private val lock: AppLockManager,
    private val network: NetworkMonitor,
    private val recoveryFile: ProfileRecoveryFile,
) : ViewModel() {
    private val requests = Mutex()
    private val mutableState = MutableStateFlow(DevicesState())
    internal val state = mutableState.asStateFlow()
    internal val locked = lock.isLocked

    // Запускается только для открытого приложения. Доставка push от этого цикла не зависит.
    internal suspend fun observe() {
        var observedWallet: Long? = null

        combine(wallets.activeWalletIdFlow, locked, network.isConnected) { id, blocked, online ->
            if (blocked || id <= 0) null else id to online
        }.distinctUntilChanged().collectLatest { session ->
            if (session == null || observedWallet != session.first) {
                observedWallet = session?.first
                mutableState.value = DevicesState()
            }
            if (session == null) return@collectLatest

            if (!session.second) {
                mutableState.update { it.copy(error = true) }
                return@collectLatest
            }

            while (currentCoroutineContext().isActive) {
                fetch(session.first)
                delay(60_000.milliseconds)
            }
        }
    }

    internal fun refresh(acknowledge: String? = null) {
        if (state.value.busy || locked.value) return

        val walletId = wallets.activeWalletId
        viewModelScope.launch { fetch(walletId, acknowledge) }
    }

    internal fun documentLaunched() = lock.documentLaunched(SystemClock.elapsedRealtime())

    internal fun documentReturned() = lock.documentReturned()

    internal fun documentCancelled() = lock.cancelDocumentReturn()

    internal suspend fun saveRecoveryFile(
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
        expectedWallet: String,
    ) {
        try {
            if (lock.requiresUnlock()) lock.isLocked.first { !it }
            check(auth.awaitWalletAddress(wallets.activeWalletId) == expectedWallet)

            val code = recoveryFile.save(resolver, uri, password)
            requests.withLock {
                check(!lock.requiresUnlock() && auth.getWalletAddress() == expectedWallet)
                devices.setRecoveryFile(code)
            }
            fetch(wallets.activeWalletId)
        } finally {
            password.fill('\u0000')
        }
    }

    internal fun dismissFeedback() {
        mutableState.update { it.copy(feedback = null) }
    }

    internal fun decideDevice(request: PendingProfileDevice, approve: Boolean) {
        if (state.value.busy || locked.value) return

        val walletId = wallets.activeWalletId
        val pending = state.value.status?.pendingDevices ?: return
        val id = request.id

        // За время свайпа список мог обновиться. Нельзя подтвердить изменившийся запрос тем же жестом.
        if (pending.singleOrNull { it.id == id } != request) return

        val merging = request.mergeToken != null

        if (merging && approve && request.mergeTarget.isNullOrBlank()) return

        val result = when {
            merging && approve -> DeviceFeedback.MergeAllowed
            merging -> DeviceFeedback.MergeDenied
            approve -> DeviceFeedback.LoginAllowed
            else -> DeviceFeedback.LoginDenied
        }

        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                requests.withLock {
                    if (locked.value || wallets.activeWalletId != walletId) return@launch

                    val status = state.value.status ?: return@launch

                    if (request !in status.pendingDevices || auth.getWalletAddress() != status.wallet) return@launch

                    devices.decideDevice(id, approve, request.mergeToken)

                    if (locked.value || wallets.activeWalletId != walletId) return@launch

                    // Если обновление списка не пройдёт, уже обработанный запрос не должен появиться снова.
                    val remaining = status.pendingDevices.filterNot { it.id == id }
                    mutableState.update { it.copy(status = status.copy(pendingDevices = remaining), feedback = result) }
                }

                fetch(walletId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (wallets.activeWalletId == walletId && !locked.value) {
                    mutableState.update { it.copy(error = true, feedback = DeviceFeedback.DecisionUnconfirmed) }
                }
            } finally {
                if (wallets.activeWalletId == walletId) mutableState.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun fetch(walletId: Long, acknowledge: String? = null) = requests.withLock {
        if (locked.value || wallets.activeWalletId != walletId || walletId <= 0) return@withLock
        mutableState.update { it.copy(busy = true, error = false) }

        try {
            val root = checkNotNull(auth.awaitWalletAddress(walletId))

            if (acknowledge != null) {
                val status = state.value.status ?: return@withLock

                if (status.wallet != root || status.alerts.none { it.id == acknowledge }) return@withLock
            }

            val response = devices.load(acknowledge)
            check(response.wallet == root && response.devices.count { it.current } == 1)

            if (!locked.value && wallets.activeWalletId == walletId && auth.getWalletAddress() == root) {
                val recognized = acknowledge != null && response.alerts.none { it.id == acknowledge }
                mutableState.update { current ->
                    val feedback = when {
                        recognized -> DeviceFeedback.LoginRecognized
                        acknowledge != null -> DeviceFeedback.DecisionUnconfirmed
                        else -> current.feedback
                    }

                    DevicesState(status = response, feedback = feedback)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (!locked.value && wallets.activeWalletId == walletId) {
                mutableState.update {
                    val feedback = if (acknowledge != null) DeviceFeedback.DecisionUnconfirmed else it.feedback
                    it.copy(error = true, feedback = feedback)
                }
            }
        } finally {
            mutableState.update { it.copy(busy = false) }
        }
    }
}
