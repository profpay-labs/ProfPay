package com.profpay.wallet.presentation.startup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.feature.settings.security.recovery.ProfileRecovery
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@HiltViewModel
class AppStateViewModel @Inject internal constructor(
    private val appStateRepository: AppStateRepository,
    internal val profileRecovery: ProfileRecovery,
) : ViewModel() {
    private val _appState = MutableStateFlow<AppStateUiState>(AppStateUiState.Loading)
    val appState: StateFlow<AppStateUiState> = _appState.asStateFlow()
    internal val profileRestore = profileRecovery.state

    init {
        refresh()
        viewModelScope.launch {
            profileRecovery.observe(appState.map { (it as? AppStateUiState.Loaded)?.appState }) { restored ->
                _appState.value = AppStateUiState.Loaded(restored)
            }
        }
    }

    fun retryConnection() = profileRecovery.retryConnection()

    fun refresh() {
        viewModelScope.launch {
            val state = appStateRepository.getAppState()
            profileRecovery.onAppStateLoaded(state)
            _appState.value = AppStateUiState.Loaded(state)
        }
    }
}

sealed interface AppStateUiState {
    data object Loading : AppStateUiState
    data class Loaded(val appState: AppState) : AppStateUiState
}
