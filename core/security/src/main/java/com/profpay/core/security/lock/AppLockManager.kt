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
    class UnlockedSession internal constructor(val returnedDocument: DocumentReturn? = null)

    class DocumentReturn internal constructor(
        internal val startedAt: Long,
        internal val isOwnerCurrent: () -> Boolean,
    ) {
        internal var returned = false
    }

    private val _isLocked = MutableStateFlow(true)
    val isLocked = _isLocked.asStateFlow()

    private val _unlockedSession = MutableStateFlow<UnlockedSession?>(null)
    val unlockedSession = _unlockedSession.asStateFlow()

    // Только в памяти процесса. Запуск и результат приходят в главном потоке Activity.
    private val _pendingDocument = MutableStateFlow<DocumentReturn?>(null)
    val pendingDocument = _pendingDocument.asStateFlow()

    fun lock() {
        cancelDocumentReturn()
        closeSession()
    }

    fun unlock() = openSession()

    private fun openSession(document: DocumentReturn? = null) {
        _isLocked.value = false
        if (_unlockedSession.value == null) _unlockedSession.value = UnlockedSession(document)

        cancelDocumentReturn()
    }

    fun beginDocumentReturn(elapsedMillis: Long, isOwnerCurrent: () -> Boolean): DocumentReturn? {
        if (_isLocked.value) return null

        return DocumentReturn(elapsedMillis, isOwnerCurrent).also { _pendingDocument.value = it }
    }

    fun documentReturned(document: DocumentReturn): Boolean {
        if (_pendingDocument.value !== document || document.returned) return false

        if (!document.isOwnerCurrent()) {
            cancelDocumentReturn(document)
            return false
        }

        document.returned = true
        return true
    }

    private fun cancelDocumentReturn() {
        _pendingDocument.value = null
    }

    fun cancelDocumentReturn(document: DocumentReturn) {
        if (_pendingDocument.value === document) _pendingDocument.value = null
    }

    fun onBackground() {
        // Пока открыт проводник, ключи для подписи тоже заблокированы.
        if (_isLocked.value || _pendingDocument.value?.returned == true) cancelDocumentReturn()
        closeSession()
    }

    private fun closeSession() {
        _unlockedSession.value = null
        _isLocked.value = true
    }

    fun onForeground(elapsedMillis: Long, deviceUnlocked: Boolean) {
        val document = _pendingDocument.value
        val quickReturn = document != null && elapsedMillis - document.startedAt in 0 until DOCUMENT_TIMEOUT_MS

        if (!deviceUnlocked) {
            lock()
        } else if (document?.returned == true && quickReturn && document.isOwnerCurrent()) {
            openSession(document)
        } else {
            cancelDocumentReturn()
        }
    }

    suspend fun requiresUnlock(): Boolean = pinManager.hasPin() && _isLocked.value

    private companion object {
        const val DOCUMENT_TIMEOUT_MS = 60_000L
    }
}
