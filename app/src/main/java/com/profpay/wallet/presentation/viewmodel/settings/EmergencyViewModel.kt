package com.profpay.wallet.presentation.viewmodel.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.DocumentReturn
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.domain.security.repository.PinRetryAfter
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.security.BackupCheck
import com.profpay.wallet.security.EmergencyPrivacy
import com.profpay.wallet.security.EmergencyProtection
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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
    val session: UnlockedSession? = null,
)

@HiltViewModel
class EmergencyViewModel @Inject constructor(
    private val pins: PinManagerImpl,
    private val protection: EmergencyProtection,
    private val lock: AppLockManager,
    private val wallets: ActiveWalletManager,
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val current = MutableStateFlow(EmergencyState())
    val state = current.asStateFlow()

    private class ReservePicker(
        val document: DocumentReturn,
        val selection: ActiveWalletManager.Selection,
    ) {
        var result: Uri? = null
        var returned = false
    }

    private var operation: Job? = null
    private var picker: ReservePicker? = null
    private var firstPin: CharArray? = null
    private var verification: BackupCheck? = null

    init {
        check(WalletSpace.current == WalletSpace.Primary)
        viewModelScope.launch {
            combine(lock.unlockedSession, lock.pendingDocument, wallets.activeWalletSelection, ::Triple)
                .collect { syncSession() }
        }
    }

    fun reload() {
        if (current.value.step == EmergencyStep.Overview) runStep { overview(it) }
    }

    fun back() {
        if (canEditDraft()) {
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

    private fun canEditDraft(): Boolean =
        current.value.session?.let(::isCurrent) == true && !current.value.busy && picker == null

    private fun canManage() = current.value.step == EmergencyStep.Overview && canEditDraft()

    fun startVerification() = runStep { session ->
        if (current.value.step != EmergencyStep.Overview || current.value.mode != EmergencyMode.Ready) return@runStep

        val check = protection.beginVerification()
        requireSession(session)
        verification = check
        nextVerification(check)
    }

    fun confirmRemoval() {
        if (canEditDraft() && current.value.step == EmergencyStep.Confirm) show(EmergencyStep.Arm)
    }

    fun enter(pin: String) = runStep { session ->
        val requireAccess = { requireSession(session) }

        when (current.value.step) {
            EmergencyStep.Authorize -> {
                if (!authorize(session, pin)) return@runStep

                val configured = pins.configured()
                requireSession(session)
                show(if (configured) EmergencyStep.Reactivate else EmergencyStep.Choose)
            }

            EmergencyStep.Choose -> {
                firstPin = pin.toCharArray()
                show(EmergencyStep.Repeat)
            }

            EmergencyStep.Repeat -> {
                val same = firstPin?.let { entered ->
                    entered.size == pin.length && entered.indices.all { entered[it] == pin[it] }
                } == true
                clearDraft()

                if (!same) {
                    show(EmergencyStep.Choose, "PIN-коды не совпали")
                    return@runStep
                }

                try {
                    enablePrivately { pins.configure(pin, requireAccess) }
                } catch (_: IllegalArgumentException) {
                    requireSession(session)
                    show(EmergencyStep.Choose, "Выберите другой PIN-код")
                    return@runStep
                }

                overview(session)
            }

            EmergencyStep.Reactivate -> {
                val reactivated = enablePrivately { pins.reactivate(pin, requireAccess) }
                requireSession(session)
                if (reactivated) {
                    overview(session, "Второй вход снова доступен.")
                } else {
                    show(EmergencyStep.Reactivate, "Неверный PIN-код")
                }
            }

            EmergencyStep.Disarm -> {
                if (!authorize(session, pin)) return@runStep

                protection.disarm(requireAccess)
                overview(session, "Удаление ключей отключено.")
            }

            EmergencyStep.Disable -> {
                if (!authorize(session, pin)) return@runStep

                protection.disarm(requireAccess)
                disableSecondaryAccess(requireAccess)
                overview(session)
            }

            EmergencyStep.Arm -> {
                if (!authorize(session, pin)) return@runStep

                protection.arm(checkNotNull(verification), requireAccess)
                overview(session)
            }

            else -> Unit
        }
    }

    fun verifyPhrase(words: String) = runStep { session ->
        if (current.value.step != EmergencyStep.Seed) return@runStep

        val check = checkNotNull(verification)
        protection.verifyPhrase(check, words)
        requireSession(session)
        nextVerification(check)
    }

    internal fun pickFile(elapsedMillis: Long = SystemClock.elapsedRealtime(), launch: (DocumentReturn) -> Unit) {
        if (!canEditDraft() || current.value.step != EmergencyStep.Reserve) return

        val document = lock.beginDocumentReturn(elapsedMillis) ?: return
        picker = ReservePicker(document, wallets.activeWalletSelection.value)
        current.value = current.value.copy(busy = true, message = null)

        try {
            launch(document)
        } catch (_: ActivityNotFoundException) {
            pickerFailed(document)
        } catch (_: SecurityException) {
            pickerFailed(document)
        }
    }

    internal fun pickerFailed(document: DocumentReturn) {
        if (picker?.document !== document) return

        picker = null
        lock.cancelDocumentReturn(document)
        current.value = current.value.copy(busy = false, message = "Не удалось открыть проводник.")
    }

    fun fileReturned(document: DocumentReturn, uri: Uri?) {
        val activePicker = picker ?: return
        if (activePicker.document !== document || activePicker.returned) return
        if (wallets.activeWalletSelection.value !== activePicker.selection) {
            syncSession()
            return
        }
        if (!lock.documentReturned(document)) return

        activePicker.result = uri
        activePicker.returned = true
        syncSession()
    }

    private fun syncSession() {
        val unlocked = lock.unlockedSession.value
        val activePicker = picker
        if (activePicker != null && wallets.activeWalletSelection.value !== activePicker.selection) {
            lock.cancelDocumentReturn(activePicker.document)
            picker = null
            clearDraft()
            current.value = EmergencyState(session = unlocked)
            if (unlocked != null) reload()
            return
        }

        if (activePicker != null) {
            val waiting = lock.pendingDocument.value === activePicker.document
            if (unlocked == null && waiting) return

            // Только быстрый возврат из того же проводника может продолжить уже начатую проверку.
            if (unlocked != null) {
                val sameSession = waiting && unlocked === current.value.session
                val automaticReturn = unlocked.returnedDocument === activePicker.document
                if (activePicker.returned && (sameSession || automaticReturn)) {
                    resumePicker(unlocked, activePicker)
                    return
                }

                if (sameSession) return
            }

            picker = null
        }

        if (unlocked === current.value.session) {
            if (operation == null && current.value.busy) current.value = current.value.copy(busy = false)
            return
        }

        operation?.cancel()
        operation = null
        clearDraft()
        current.value = EmergencyState(session = unlocked)
        if (unlocked != null) reload()
    }

    private fun resumePicker(session: UnlockedSession, activePicker: ReservePicker) {
        picker = null
        current.value = current.value.copy(session = session, busy = false)
        val uri = activePicker.result ?: return

        runStep { unlocked ->
            val check = checkNotNull(verification)
            val buffer = ByteArray(257)

            try {
                val size = withContext(io) { readReserve(uri, buffer) }
                requireSession(unlocked)
                check(wallets.activeWalletSelection.value === activePicker.selection)

                val bytes = buffer.copyOf(size)

                try {
                    protection.verifyReserve(check, bytes)
                } finally {
                    bytes.fill(0)
                }

                requireSession(unlocked)
                check(wallets.activeWalletSelection.value === activePicker.selection)
                nextVerification(check)
            } finally {
                buffer.fill(0)
            }
        }
    }

    private fun readReserve(uri: Uri, buffer: ByteArray): Int =
        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            var size = 0

            while (size < buffer.size) {
                val count = input.read(buffer, size, buffer.size - size)
                if (count < 0) break

                require(count > 0)
                size += count
            }

            size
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

    private suspend fun <T> enablePrivately(action: suspend () -> T): T = withContext(io) {
        // Не оставляем уведомления активными между записью PIN и завершением переключения.
        try {
            EmergencyPrivacy.suppress(context)
            action()
        } finally {
            withContext(NonCancellable) {
                if (!pins.enabled()) EmergencyPrivacy.resume(context)
            }
        }
    }

    private suspend fun disableSecondaryAccess(requireAccess: () -> Unit) = withContext(io) {
        try {
            pins.disable(requireAccess)
        } finally {
            withContext(NonCancellable) {
                if (!pins.enabled()) EmergencyPrivacy.resume(context)
            }
        }
    }

    private suspend fun authorize(session: UnlockedSession, pin: String): Boolean {
        val accepted = pins.validatePin(pin)
        requireSession(session)
        if (accepted) return true

        show(current.value.step, "Неверный PIN-код")
        return false
    }

    private suspend fun overview(session: UnlockedSession, message: String? = null) {
        requireSession(session)
        clearDraft()

        // Если чтение состояния не удалось, не показываем удаление как выключенное.
        current.value = EmergencyState(busy = true, session = session)
        val mode = when {
            !pins.enabled() -> if (pins.configured()) EmergencyMode.Paused else EmergencyMode.Unconfigured
            protection.armed() -> EmergencyMode.Armed
            protection.secondaryWalletReady() -> EmergencyMode.Ready
            else -> EmergencyMode.NeedsWallet
        }

        requireSession(session)
        current.value = EmergencyState(mode = mode, busy = true, message = message, session = session)
    }

    private fun show(step: EmergencyStep, message: String? = null) {
        current.value = current.value.copy(step = step, message = message)
    }

    private fun runStep(block: suspend (UnlockedSession) -> Unit) {
        val session = current.value.session ?: return
        if (!canEditDraft()) return

        current.value = current.value.copy(busy = true, message = null)
        operation = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                requireSession(session)
                block(session)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (retry: PinRetryAfter) {
                requireSession(session)
                show(current.value.step, "Повторите через ${retry.seconds} с")
            } catch (_: Exception) {
                requireSession(session)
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
                if (isCurrent(session)) {
                    operation = null
                    current.value = current.value.copy(busy = false)
                }
            }
        }

        operation?.start()
    }

    private fun isCurrent(session: UnlockedSession): Boolean = lock.unlockedSession.value === session

    private fun requireSession(session: UnlockedSession) {
        if (!isCurrent(session)) throw CancellationException("Emergency setup session ended")
    }

    private fun clearDraft() {
        firstPin?.fill('\u0000')
        firstPin = null
        verification = null
    }

    override fun onCleared() {
        picker?.let { lock.cancelDocumentReturn(it.document) }
        picker = null
        clearDraft()
    }
}
