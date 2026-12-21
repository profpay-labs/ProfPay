package com.profpay.wallet.presentation.viewmodel

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.initializer.RestoreLocalProfile
import com.profpay.wallet.security.ProfileRecoveryFile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

/**
 * ViewModel для определения состояния приложения.
 * Используется для навигации на стартовый экран.
 */
@HiltViewModel
class AppStateViewModel @Inject constructor(
    private val appStateRepository: AppStateRepository,
    private val restoreLocalProfile: RestoreLocalProfile,
    private val network: NetworkMonitor,
    private val wallets: ActiveWalletManager,
    private val history: WalletHistorySync,
    private val lock: AppLockManager,
    private val recoveryFile: ProfileRecoveryFile,
) : ViewModel() {

    private val _appState = MutableStateFlow<AppStateUiState>(AppStateUiState.Loading)
    val appState: StateFlow<AppStateUiState> = _appState.asStateFlow()

    private val retries = MutableStateFlow(0L)
    private var needsDeviceApproval = false
    private var syncedReserve: String? = null
    private val restore = MutableStateFlow<ProfileRestoreState?>(null)
    internal val profileRestore = restore.asStateFlow()

    fun retryConnection() {
        network.recheck()
        if (!network.state.value.internet) return

        if (network.state.value.profilePending) {
            // При возврате сети проверка стартует сама. Повторный тап не прерывает текущую попытку.
            val phase = restore.value
            if (phase in retryableStates && restore.compareAndSet(phase, ProfileRestoreState.Restoring)) {
                retries.update { it + 1 }
            }
        } else {
            history.requestBalanceRefresh(wallets.activeWalletId)
        }
    }

    init {
        loadAppState()
        viewModelScope.launch { observeProfile() }
    }

    private fun loadAppState() {
        viewModelScope.launch {
            val state = appStateRepository.getAppState()
            network.profilePending(state == AppState.NeedsProfileRestore)
            _appState.value = AppStateUiState.Loaded(state)
        }
    }

    private suspend fun observeProfile() {
        combine(
            lock.isLocked,
            appState,
            network.isConnected,
            retries,
            history.reserveAddress,
        ) { locked, ui, online, retry, reserve ->
            val identity = (ui as? AppStateUiState.Loaded)?.appState
            val hasWallet = identity == AppState.NeedsProfileRestore ||
                (identity as? AppState.Registered)?.hasWallets == true

            // Сохранение userId не должно запускать ещё одну проверку той же сессии.
            if (locked || !hasWallet) null else ProfileCheck(online, retry, reserve)
        }.distinctUntilChanged().collectLatest { check ->
            val pending = network.state.value.profilePending ||
                (appState.value as? AppStateUiState.Loaded)?.appState == AppState.NeedsProfileRestore
            restore.value = when {
                check == null || !pending -> null
                !check.online -> ProfileRestoreState.Offline
                else -> ProfileRestoreState.Restoring
            }

            if (check?.online == true) restoreProfileWhenOnline(pending, check.reserve)
        }
    }

    private suspend fun restoreProfileWhenOnline(pending: Boolean, reserve: String?) {
        repeat(3) { attempt ->
            val state = try {
                if (needsDeviceApproval) restoreLocalProfile.synchronize(force = true) else restoreLocalProfile()
                needsDeviceApproval = false
                if (reserve != null && reserve != syncedReserve) {
                    if (history.requestBalanceRefresh(wallets.activeWalletId)) syncedReserve = reserve
                }
                if (!pending) return

                appStateRepository.getAppState()
            } catch (error: CancellationException) {
                throw error
            } catch (error: ProfileAccessRequired) {
                showApprovalState(error.admission)
                return
            } catch (error: Exception) {
                val detail = when (error) {
                    is ApiException -> "HTTP ${error.httpCode}, ${error.errorCode}"
                    else -> error.javaClass.simpleName
                }
                Log.w("ProfileRestore", "Profile restore failed: $detail")
                if (attempt < 2) delay((2_000L * (attempt + 1)).milliseconds)
                return@repeat
            }

            // При отсутствии адресов проверка может закончиться без записи профиля.
            if (state !is AppState.Registered || !state.hasWallets) {
                restore.value = ProfileRestoreState.Failed
                return
            }

            restore.value = ProfileRestoreState.Restored
            network.profilePending(false)
            _appState.value = AppStateUiState.Loaded(state)
            history.requestBalanceRefresh(wallets.activeWalletId)
            return
        }

        if (pending) restore.value = ProfileRestoreState.Failed
    }

    private fun showApprovalState(admission: RestoreAdmission) {
        needsDeviceApproval = true
        network.profilePending(true)
        restore.value = when (admission) {
            RestoreAdmission.Waiting -> ProfileRestoreState.DeviceApproval
            RestoreAdmission.Denied -> ProfileRestoreState.DeviceDenied
            RestoreAdmission.InvalidRecoveryFile -> ProfileRestoreState.InvalidFile
            RestoreAdmission.Allowed -> ProfileRestoreState.Failed
        }
    }

    internal fun recoveryDocumentLaunched() = lock.documentLaunched(SystemClock.elapsedRealtime())

    internal fun recoveryDocumentReturned() = lock.documentReturned()

    internal fun recoveryDocumentUnavailable() {
        lock.cancelDocumentReturn()
        restore.value = ProfileRestoreState.InvalidFile
    }

    internal fun recoverKnownProfile(resolver: ContentResolver, uri: Uri, password: CharArray) {
        val phase = restore.value
        if (phase !in fileStates || !restore.compareAndSet(phase, ProfileRestoreState.Restoring)) {
            password.fill('\u0000')
            return
        }

        viewModelScope.launch {
            try {
                if (lock.requiresUnlock()) lock.isLocked.first { !it }
                val code = recoveryFile.open(resolver, uri, password)
                restoreLocalProfile.synchronize(recoveryCode = code, force = true)
                needsDeviceApproval = false

                network.profilePending(false)
                _appState.value = AppStateUiState.Loaded(appStateRepository.getAppState())
                restore.value = ProfileRestoreState.Restored
                history.requestBalanceRefresh(wallets.activeWalletId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (approval: ProfileAccessRequired) {
                showApprovalState(approval.admission)
            } catch (_: Exception) {
                restore.value = ProfileRestoreState.InvalidFile
            } finally {
                password.fill('\u0000')
            }
        }
    }

    /** Перезагрузить состояние после онбординга. */
    fun refresh() {
        loadAppState()
    }

    private companion object {
        val fileStates = setOf(ProfileRestoreState.DeviceApproval, ProfileRestoreState.InvalidFile)
        val retryableStates = fileStates + setOf(ProfileRestoreState.Failed, ProfileRestoreState.DeviceDenied)
    }
}

private data class ProfileCheck(val online: Boolean, val retry: Long, val reserve: String?)

internal enum class ProfileRestoreState { Restoring, Offline, Failed, Restored, DeviceApproval, DeviceDenied, InvalidFile }

sealed interface AppStateUiState {
    data object Loading : AppStateUiState
    data class Loaded(val appState: AppState) : AppStateUiState
}
