package com.profpay.wallet.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.data.transfer.service.HistorySync
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.initializer.RestoreLocalProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    private val history: HistorySync,
    private val lock: AppLockManager,
) : ViewModel() {

    private val _appState = MutableStateFlow<AppStateUiState>(AppStateUiState.Loading)
    val appState: StateFlow<AppStateUiState> = _appState.asStateFlow()

    private val retries = MutableStateFlow(0L)
    private val restore = MutableStateFlow<ProfileRestoreState?>(null)
    internal val profileRestore = restore.asStateFlow()

    fun retryConnection() {
        network.recheck()
        if (!network.state.value.internet) return

        if (network.state.value.profilePending) {
            // При возврате сети проверка стартует сама. Повторный тап не прерывает текущую попытку.
            if (restore.compareAndSet(ProfileRestoreState.Failed, ProfileRestoreState.Restoring)) {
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
        combine(lock.isLocked, appState, network.isConnected, retries) { locked, ui, online, retry ->
            val identity = (ui as? AppStateUiState.Loaded)?.appState
            val hasWallet = identity == AppState.NeedsProfileRestore ||
                (identity as? AppState.Registered)?.hasWallets == true

            // Сохранение userId не должно запускать ещё одну проверку той же сессии.
            if (locked || !hasWallet) null else ProfileCheck(online, retry)
        }.distinctUntilChanged().collectLatest { check ->
            val pending = (appState.value as? AppStateUiState.Loaded)?.appState == AppState.NeedsProfileRestore
            restore.value = when {
                check == null || !pending -> null
                !check.online -> ProfileRestoreState.Offline
                else -> ProfileRestoreState.Restoring
            }

            if (check?.online == true) restoreProfileWhenOnline(pending)
        }
    }

    private suspend fun restoreProfileWhenOnline(pending: Boolean) {
        repeat(3) { attempt ->
            val state = try {
                restoreLocalProfile()
                if (!pending) return

                appStateRepository.getAppState()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val detail = when (error) {
                    is ApiException -> "HTTP ${error.httpCode}, ${error.errorCode}"
                    else -> error.javaClass.simpleName
                }
                Log.w("ProfileRestore", "Profile restore failed: $detail")
                if (attempt < 2) delay(2_000L * (attempt + 1))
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

    /** Перезагрузить состояние после онбординга. */
    fun refresh() {
        loadAppState()
    }
}

private data class ProfileCheck(val online: Boolean, val retry: Long)

internal enum class ProfileRestoreState { Restoring, Offline, Failed, Restored }

sealed interface AppStateUiState {
    data object Loading : AppStateUiState
    data class Loaded(val appState: AppState) : AppStateUiState
}
