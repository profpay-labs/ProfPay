package com.profpay.feature.auth.presentation.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.config.repository.BiometricSettingsRepository
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.PinRetryAfter
import com.profpay.domain.security.repository.WalletPrivacy
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class PinLockViewModel @Inject constructor(
    private val pinManager: PinManager,
    private val appLockManager: AppLockManager,
    @param:IoDispatcher private val io: CoroutineDispatcher,
    private val biometrics: BiometricSettingsRepository,
    private val privacy: WalletPrivacy,
) : ViewModel() {
    private val _uiState = MutableStateFlow<PinUiState>(PinUiState.Idle)
    val uiState = _uiState.asStateFlow()

    private val _lockState = MutableStateFlow(LockState.Checking)
    val lockState = _lockState.asStateFlow()

    private val _notificationPinOnly = MutableStateFlow(false)
    val notificationPinOnly = _notificationPinOnly.asStateFlow()

    internal val biometricSettings get() = biometrics.settings
    internal fun isPrivate() = privacy.isPrivate()

    private var operation: Job? = null
    private var backgrounded = false

    fun onBackground(screenOff: Boolean = false) {
        backgrounded = true
        if (screenOff) appLockManager.lock() else appLockManager.onBackground()

        operation?.cancel()
        _uiState.value = PinUiState.Idle
        _lockState.value = LockState.Checking
    }

    fun onForeground(elapsedMillis: Long, deviceUnlocked: Boolean) {
        backgrounded = false
        appLockManager.onForeground(elapsedMillis, deviceUnlocked)

        if (!appLockManager.isLocked.value) {
            _lockState.value = LockState.None
            return
        }

        if (_lockState.value == LockState.None || _lockState.value == LockState.Checking) {
            checkPinState()
        }
    }

    fun checkPinState() {
        if (backgrounded) return

        operation?.cancel()
        _lockState.value = LockState.Checking
        _uiState.value = PinUiState.Idle

        operation = viewModelScope.launch {
            _lockState.value = try {
                if (pinManager.hasPin()) LockState.RequireUnlock else LockState.RequireCreation
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                LockState.Unavailable
            }
        }
    }

    fun requireNotificationPin() {
        _notificationPinOnly.value = true
        appLockManager.lock()

        if (_lockState.value != LockState.RequireUnlock && _lockState.value != LockState.Switching) {
            checkPinState()
        }
    }

    fun unlockWithBiometric() {
        if (backgrounded || _notificationPinOnly.value || _uiState.value == PinUiState.Loading) return

        operation?.cancel()
        complete(LockState.RequireUnlock)
    }

    fun acceptHandoff() {
        if (backgrounded || _notificationPinOnly.value) return

        operation?.cancel()
        appLockManager.unlock()
        _lockState.value = LockState.None
    }

    fun saveNewPin(pin: String) = submit(pin, creating = true)

    fun validatePin(pin: String) = submit(pin, creating = false)

    private fun submit(pin: String, creating: Boolean) {
        // Отложенный ввод с клавиатуры не должен завершать вход после onStop.
        if (backgrounded || !_uiState.compareAndSet(PinUiState.Idle, PinUiState.Loading)) return

        operation = viewModelScope.launch {
            try {
                if (creating) {
                    withContext(io) { pinManager.savePin(pin) }
                    complete(LockState.RequireCreation)
                } else if (_lockState.value == LockState.RequireUnlock) {
                    when (withContext(io) { pinManager.login(pin) }) {
                        PinMatch.Current -> {
                            _notificationPinOnly.value = false
                            complete(LockState.RequireUnlock)
                        }

                        PinMatch.Other -> _lockState.value = LockState.Switching
                        PinMatch.Denied -> _uiState.value = PinUiState.ValidationFailed
                    }
                } else if (withContext(io) { pinManager.validatePin(pin) }) {
                    complete(LockState.RequireUnlock)
                } else {
                    _uiState.value = PinUiState.ValidationFailed
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (limit: PinRetryAfter) {
                for (seconds in limit.seconds downTo 1) {
                    _uiState.value = PinUiState.Cooldown(seconds)
                    delay(1_000)
                }

                _uiState.value = PinUiState.Idle
            } catch (_: IllegalArgumentException) {
                _uiState.value = PinUiState.Error("Выберите другой PIN-код.")
            } catch (_: Exception) {
                ensureActive()
                val action = if (creating) "сохранить" else "проверить"
                _uiState.value = PinUiState.Error("Не удалось $action PIN-код. Повторите попытку.")
            }
        }
    }

    private fun complete(expected: LockState) {
        // Экран смены PIN в настройках имеет свою ViewModel и не управляет сессией приложения.
        if (_lockState.value == expected) {
            appLockManager.unlock()
            _lockState.value = LockState.None
        }

        _uiState.value = PinUiState.Success
    }

    fun resetState() {
        _uiState.value = PinUiState.Idle
    }
}

sealed interface PinUiState {
    data object Idle : PinUiState

    data object Loading : PinUiState

    data object Success : PinUiState

    data object ValidationFailed : PinUiState

    data class Cooldown(
        val seconds: Int,
    ) : PinUiState

    data class Error(
        val message: String,
    ) : PinUiState
}

enum class LockState {
    Checking,
    Switching,
    RequireUnlock,
    RequireCreation,
    Unavailable,
    None,
}
