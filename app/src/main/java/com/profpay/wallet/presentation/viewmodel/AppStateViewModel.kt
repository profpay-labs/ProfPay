package com.profpay.wallet.presentation.viewmodel

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.wallet.initializer.ProfileRecovery
import com.profpay.wallet.security.DocumentAccessExpired
import com.profpay.wallet.security.WalletDocumentAccess
import com.profpay.wallet.security.WalletDocumentAccess.Request
import com.profpay.wallet.security.WalletDocumentAccess.Session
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
    private val recovery: ProfileRecovery,
    private val documentAccess: WalletDocumentAccess,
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

    internal fun recoveryDocumentLaunched(): Request? = documentAccess.begin()

    internal fun recoveryDocumentReturned(request: Request) = documentAccess.returned(request)

    internal fun recoveryDocumentCancelled(request: Request) = documentAccess.cancel(request)

    internal fun recoveryDocumentUnavailable() = recovery.documentUnavailable()

    internal suspend fun awaitDocumentSession(request: Request): Session? = try {
        documentAccess.awaitSession(request)
    } catch (_: DocumentAccessExpired) {
        null
    }

    internal fun canUseRecoveryDocument(session: Session) = documentAccess.isCurrent(session)

    internal suspend fun awaitDocumentInvalidation(session: Session) = documentAccess.awaitInvalidation(session)

    internal fun recoverKnownProfile(session: Session, resolver: ContentResolver, uri: Uri, password: CharArray) {
        recovery.restoreFromFile(session, resolver, uri, password)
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
