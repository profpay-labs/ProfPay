package com.profpay.wallet.presentation.viewmodel.settings

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.domain.security.repository.PinRetryAfter
import com.profpay.wallet.security.BackupCheck
import com.profpay.wallet.security.EmergencyPrivacy
import com.profpay.wallet.security.EmergencyProtection
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class EmergencyStep {
    Overview,
    Authorize,
    Choose,
    Repeat,
    Reactivate,
    Seed,
    Reserve,
    Confirm,
    Arm,
    Disable,
    Disarm,
}

enum class EmergencyMode(
    val enabled: Boolean,
) {
    Unconfigured(false),
    Paused(false),
    NeedsWallet(true),
    Ready(true),
    Armed(true),
}

data class EmergencyState(
    val step: EmergencyStep = EmergencyStep.Overview,
    val mode: EmergencyMode? = null,
    val busy: Boolean = false,
    val address: String = "",
    val message: String? = null,
)

@HiltViewModel
class EmergencyViewModel @Inject constructor(
    private val pins: PinManagerImpl,
    private val protection: EmergencyProtection,
    private val lock: AppLockManager,
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val current = MutableStateFlow(EmergencyState())
    val state = current.asStateFlow()

    private var firstPin: CharArray? = null
    private var verification: BackupCheck? = null

    init {
        check(WalletSpace.current == WalletSpace.Primary)
        reload()
    }

    fun reload() {
        if (current.value.step == EmergencyStep.Overview) runStep { overview() }
    }

    fun back() {
        if (!current.value.busy) {
            clearDraft()
            current.value = current.value.copy(step = EmergencyStep.Overview, message = null, address = "")
        }
    }

    fun requestSetup() {
        if (canManage() && current.value.mode?.enabled == false) show(EmergencyStep.Authorize)
    }

    fun requestDisable() {
        if (canManage() && current.value.mode?.enabled == true) show(EmergencyStep.Disable)
    }

    fun disarm() {
        if (canManage() && current.value.mode == EmergencyMode.Armed) show(EmergencyStep.Disarm)
    }

    private fun canManage() = current.value.step == EmergencyStep.Overview && !current.value.busy

    fun startVerification() = runStep {
        if (current.value.step != EmergencyStep.Overview || current.value.mode != EmergencyMode.Ready) return@runStep

        val check = protection.beginVerification()
        verification = check
        nextVerification(check)
    }

    fun confirmRemoval() {
        if (!current.value.busy && current.value.step == EmergencyStep.Confirm) show(EmergencyStep.Arm)
    }

    fun enter(pin: String) = runStep {
        when (current.value.step) {
            EmergencyStep.Authorize -> {
                if (!authorize(pin)) return@runStep

                show(if (pins.configured()) EmergencyStep.Reactivate else EmergencyStep.Choose)
            }

            EmergencyStep.Choose -> {
                firstPin = pin.toCharArray()
                show(EmergencyStep.Repeat)
            }

            EmergencyStep.Repeat -> {
                val same = pin.contentEquals(firstPin?.concatToString())
                clearDraft()

                if (!same) {
                    show(EmergencyStep.Choose, "PIN-коды не совпали")
                    return@runStep
                }

                try {
                    enablePrivately { pins.configure(pin) }
                } catch (_: IllegalArgumentException) {
                    show(EmergencyStep.Choose, "Выберите другой PIN-код")
                    return@runStep
                }

                overview()
            }

            EmergencyStep.Reactivate -> {
                if (enablePrivately { pins.reactivate(pin) }) {
                    overview("Второй вход снова доступен.")
                } else {
                    show(EmergencyStep.Reactivate, "Неверный PIN-код")
                }
            }

            EmergencyStep.Disarm -> {
                if (!authorize(pin)) return@runStep

                protection.disarm()
                overview("Удаление ключей отключено.")
            }

            EmergencyStep.Disable -> {
                if (!authorize(pin)) return@runStep

                protection.disarm()
                pins.disable()
                EmergencyPrivacy.resume(context)
                overview()
            }

            EmergencyStep.Arm -> {
                if (!authorize(pin)) return@runStep

                protection.arm(checkNotNull(verification))
                overview()
            }

            else -> Unit
        }
    }

    fun verifyPhrase(words: String) = runStep {
        val check = checkNotNull(verification)
        protection.verifyPhrase(check, words)
        nextVerification(check)
    }

    fun pickFile(launch: () -> Unit) {
        if (current.value.busy || current.value.step != EmergencyStep.Reserve) return

        lock.documentLaunched(SystemClock.elapsedRealtime())
        try {
            launch()
        } catch (_: android.content.ActivityNotFoundException) {
            pickerFailed()
        } catch (_: SecurityException) {
            pickerFailed()
        }
    }

    private fun pickerFailed() {
        lock.cancelDocumentReturn()
        show(EmergencyStep.Reserve, "Не удалось открыть проводник.")
    }

    fun fileReturned(uri: Uri?) {
        lock.documentReturned()
        if (uri == null) return

        runStep(waitForUnlock = true) {
            val check = checkNotNull(verification)
            val bytes = checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                val buffer = ByteArray(257)
                var size = 0

                while (size < buffer.size) {
                    val count = input.read(buffer, size, buffer.size - size)
                    if (count < 0) break
                    require(count > 0)

                    size += count
                }

                buffer.copyOf(size)
            }

            protection.verifyReserve(check, bytes)
            nextVerification(check)
        }
    }

    private fun nextVerification(check: BackupCheck) {
        val root = check.nextRoot
        val step = when {
            root != null -> EmergencyStep.Seed
            check.complete -> EmergencyStep.Confirm
            else -> EmergencyStep.Reserve
        }

        current.value = current.value.copy(step = step, address = root?.address.orEmpty(), message = null)
    }

    private suspend fun <T> enablePrivately(action: suspend () -> T): T {
        // Не оставляем уведомления активными между записью PIN и завершением переключения.
        try {
            EmergencyPrivacy.suppress(context)

            return action()
        } finally {
            withContext(NonCancellable) {
                if (!pins.enabled()) EmergencyPrivacy.resume(context)
            }
        }
    }

    private suspend fun authorize(pin: String): Boolean {
        if (pins.validatePin(pin)) return true

        show(current.value.step, "Неверный PIN-код")
        return false
    }

    private suspend fun overview(message: String? = null) {
        clearDraft()

        // Если чтение состояния не удалось, не показываем удаление как выключенное.
        current.value = EmergencyState(busy = true)

        val mode = when {
            !pins.enabled() -> if (pins.configured()) EmergencyMode.Paused else EmergencyMode.Unconfigured
            protection.armed() -> EmergencyMode.Armed
            protection.secondaryWalletReady() -> EmergencyMode.Ready
            else -> EmergencyMode.NeedsWallet
        }

        current.value = EmergencyState(mode = mode, busy = true, message = message)
    }

    private fun show(step: EmergencyStep, message: String? = null) {
        current.value = current.value.copy(step = step, message = message)
    }

    private fun runStep(waitForUnlock: Boolean = false, block: suspend () -> Unit) {
        if (current.value.busy) return
        current.value = current.value.copy(busy = true, message = null)

        viewModelScope.launch {
            try {
                if (waitForUnlock) lock.isLocked.first { !it }
                check(!lock.isLocked.value)

                withContext(io) { block() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (retry: PinRetryAfter) {
                show(current.value.step, "Повторите через ${retry.seconds} с")
            } catch (_: Exception) {
                val message = when (current.value.step) {
                    EmergencyStep.Seed -> "Слова не соответствуют проверяемому адресу."
                    EmergencyStep.Reserve -> "Копия не подошла. Проверьте файл Системного TRX."
                    EmergencyStep.Overview -> if (current.value.mode == null) {
                        "Не удалось проверить настройки защиты. Повторите попытку."
                    } else {
                        "Не удалось начать проверку. Убедитесь, что оба кошелька доступны."
                    }
                    else -> "Не удалось изменить защиту. Повторите проверку."
                }
                show(current.value.step, message)
            } finally {
                current.value = current.value.copy(busy = false)
            }
        }
    }

    private fun clearDraft() {
        firstPin?.fill('\u0000')
        firstPin = null
        verification = null
    }

    override fun onCleared() = clearDraft()
}
