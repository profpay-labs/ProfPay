package com.profpay.wallet.presentation.viewmodel

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.wallet.initializer.ProfileRecovery
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@HiltViewModel
class AppStateViewModel @Inject constructor(
    private val appStateRepository: AppStateRepository,
    private val recovery: ProfileRecovery,
    private val lock: AppLockManager,
) : ViewModel() {
    private val _appState = MutableStateFlow<AppStateUiState>(AppStateUiState.Loading)
    val appState: StateFlow<AppStateUiState> = _appState.asStateFlow()
    internal val profileRestore = recovery.state

    init {
        refresh()
        viewModelScope.launch {
            recovery.observe(appState.map { (it as? AppStateUiState.Loaded)?.appState }) { restored ->
                _appState.value = AppStateUiState.Loaded(restored)
            }
        }
    }

    fun retryConnection() = recovery.retryConnection()

    internal fun recoveryDocumentLaunched() = lock.documentLaunched(SystemClock.elapsedRealtime())

    internal fun recoveryDocumentReturned() = lock.documentReturned()

    internal fun recoveryDocumentUnavailable() {
        lock.cancelDocumentReturn()
        recovery.documentUnavailable()
    }

    internal fun recoverKnownProfile(resolver: ContentResolver, uri: Uri, password: CharArray) {
        recovery.restoreFromFile(resolver, uri, password)
    }

    fun refresh() {
        viewModelScope.launch {
            val state = appStateRepository.getAppState()
            recovery.onAppStateLoaded(state)
            _appState.value = AppStateUiState.Loaded(state)
        }
    }
}

sealed interface AppStateUiState {
    data object Loading : AppStateUiState
    data class Loaded(val appState: AppState) : AppStateUiState
}
