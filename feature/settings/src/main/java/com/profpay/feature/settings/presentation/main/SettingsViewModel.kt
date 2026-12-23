package com.profpay.feature.settings.presentation.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import com.profpay.domain.user.repository.local.SettingsLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SettingsEvent {
    data class ShowError(val message: String) : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsLocalRepository,
    private val amlSettings: AutoAmlSettingsRepository,
) : ViewModel() {
    private val messages = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()

    private val access = Mutex()
    private val telegram = MutableStateFlow(false)
    val telegramEnabled = telegram.asStateFlow()

    val autoAmlEnabled = amlSettings.enabled

    init {
        viewModelScope.launch {
            try {
                access.withLock { telegram.value = settings.get()?.isBotActive == true }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                messages.send(SettingsEvent.ShowError("Не удалось загрузить настройки уведомлений"))
            }
        }
    }

    fun setAutoAmlEnabled(enabled: Boolean) {
        amlSettings.setEnabled(enabled)
    }

    fun setTelegramEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                access.withLock {
                    settings.createDefaultIfNotExists()
                    settings.updateBotActive(enabled)
                    telegram.value = enabled
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                messages.send(SettingsEvent.ShowError("Не удалось сохранить настройку Telegram"))
            }
        }
    }
}
