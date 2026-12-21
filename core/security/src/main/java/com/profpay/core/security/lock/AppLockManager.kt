package com.profpay.core.security.lock

import com.profpay.domain.security.repository.PinManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppLockManager @Inject constructor(
    private val pinManager: PinManager,
) {
    class UnlockedSession internal constructor()

    private val _isLocked = MutableStateFlow(true)
    val isLocked = _isLocked.asStateFlow()

    private val _unlockedSession = MutableStateFlow<UnlockedSession?>(null)
    val unlockedSession = _unlockedSession.asStateFlow()

    // Только в памяти процесса. Запуск и результат приходят в главном потоке Activity.
    private var pickerStartedAt: Long? = null
    private var pickerReturned = false

    fun lock() {
        cancelDocumentReturn()
        closeSession()
    }

    fun unlock() {
        cancelDocumentReturn()
        _isLocked.value = false
        if (_unlockedSession.value == null) _unlockedSession.value = UnlockedSession()
    }

    fun documentLaunched(elapsedMillis: Long) {
        if (!_isLocked.value) {
            pickerStartedAt = elapsedMillis
            pickerReturned = false
        }
    }

    fun documentReturned() {
        pickerReturned = pickerStartedAt != null
    }

    fun cancelDocumentReturn() {
        pickerStartedAt = null
        pickerReturned = false
    }

    fun onBackground() {
        // Пока открыт проводник, ключи для подписи тоже заблокированы.
        if (_isLocked.value || pickerReturned) cancelDocumentReturn()
        closeSession()
    }

    private fun closeSession() {
        _unlockedSession.value = null
        _isLocked.value = true
    }

    fun onForeground(elapsedMillis: Long, deviceUnlocked: Boolean) {
        val startedAt = pickerStartedAt
        val quickReturn = startedAt != null && elapsedMillis - startedAt in 0 until DOCUMENT_TIMEOUT_MS

        if (!deviceUnlocked) {
            lock()
        } else if (pickerReturned && quickReturn) {
            unlock()
        } else {
            cancelDocumentReturn()
        }
    }

    suspend fun requiresUnlock(): Boolean = pinManager.hasPin() && _isLocked.value

    private companion object {
        const val DOCUMENT_TIMEOUT_MS = 60_000L
    }
}
