package com.profpay.wallet.presentation.viewmodel.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.UserRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class SettingsProfile(
    val userId: Long,
    val appId: String,
    val telegramId: Long?,
    val username: String?,
) {
    val linked: Boolean get() = telegramId != null && telegramId > 0

    val handle: String?
        get() = username?.trim()?.trimStart('@')
            ?.takeIf { linked && it.isNotBlank() }
            ?.let { "@$it" }

    val title: String get() = handle ?: "Аккаунт ProfPay"
}

internal sealed interface ProfileState {
    data object Loading : ProfileState
    data object Unavailable : ProfileState
    data class Ready(val profile: SettingsProfile) : ProfileState
}

@HiltViewModel
class SettingsAccountViewModel @Inject constructor(
    private val profileRepo: ProfileLocalRepository,
    private val userRepository: UserRepository,
    appState: AppStateRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private var refresh: Job? = null

    internal val state = combine(
        appState.observeAppState(),
        profileRepo.observeTelegramId(),
        profileRepo.observeTelegramUsername(),
    ) { identity, id, username ->
        if (identity is AppState.Registered && identity.appId.isNotBlank()) {
            ProfileState.Ready(SettingsProfile(identity.userId, identity.appId, id, username))
        } else {
            ProfileState.Unavailable
        }
    }.flowOn(ioDispatcher)
        .catch { emit(ProfileState.Unavailable) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileState.Loading)

    fun refreshTelegram() {
        if (refresh?.isActive == true) return

        refresh = viewModelScope.launch(ioDispatcher) {
            try {
                val telegram = userRepository.getTelegramData(profileRepo.getAppId()).getOrThrow()
                profileRepo.updateTelegram(telegramId = telegram.telegramId, username = telegram.username)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // При сбое оставляем данные Room. Сообщение исключения может содержать APP ID.
                android.util.Log.w("SettingsAccount", "Telegram refresh failed (${error.javaClass.simpleName})")
            }
        }
    }
}
