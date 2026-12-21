package com.profpay.wallet.presentation.viewmodel.wallet

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class WalletSystemTRXScreenViewModel @Inject constructor(
    private val repository: CentralAddressLocalRepository,
    private val active: ActiveWalletManager,
    private val lock: AppLockManager,
    private val savedState: SavedStateHandle,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    internal val reserve = repository.observeSummary()
        .map(::ReserveState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    internal fun launchDocumentPicker(kind: ReserveDocument, launch: () -> Unit): Boolean {
        val walletId = active.activeWalletId
        if (walletId <= 0) return false

        savedState[kind.stateKey] = walletId
        lock.documentLaunched(SystemClock.elapsedRealtime())

        try {
            launch()
        } catch (error: RuntimeException) {
            savedState.remove<Long>(kind.stateKey)
            lock.cancelDocumentReturn()
            throw error
        }

        return true
    }

    internal fun documentReturned(kind: ReserveDocument): Long? {
        lock.documentReturned()
        return savedState.remove<Long>(kind.stateKey)
    }

    suspend fun createReserve() = withContext(ioDispatcher) {
        check(!lock.requiresUnlock())
        repository.create()
    }

    internal suspend fun saveBackup(
        resolver: ContentResolver,
        uri: Uri,
        selectedWalletId: Long?,
    ) = withContext(ioDispatcher) {
        val walletId = awaitSelectedWallet(selectedWalletId)
        val data = repository.exportBackup(walletId)

        requireUnlockedWallet(walletId)
        checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(data) }

        val saved = readBackup(resolver, uri)
        check(saved.contentEquals(data))

        requireUnlockedWallet(walletId)
        repository.verifyBackup(walletId, saved)
    }

    internal suspend fun restoreBackup(
        resolver: ContentResolver,
        uri: Uri,
        selectedWalletId: Long?,
    ) = withContext(ioDispatcher) {
        val walletId = awaitSelectedWallet(selectedWalletId)
        val data = readBackup(resolver, uri)

        requireUnlockedWallet(walletId)
        repository.restoreBackup(walletId, data)
    }

    private suspend fun awaitSelectedWallet(selectedWalletId: Long?): Long {
        val walletId = selectedWalletId ?: throw ReserveBackupWalletChanged()
        if (walletId != active.activeWalletId) throw ReserveBackupWalletChanged()
        if (lock.requiresUnlock()) lock.isLocked.first { !it }

        requireUnlockedWallet(walletId)
        return walletId
    }

    private suspend fun requireUnlockedWallet(walletId: Long) {
        check(!lock.requiresUnlock())
        if (walletId != active.activeWalletId) throw ReserveBackupWalletChanged()
    }

    private fun readBackup(resolver: ContentResolver, uri: Uri): ByteArray =
        checkNotNull(resolver.openInputStream(uri)).use { input ->
            val buffer = ByteArray(257)
            var size = 0

            while (size < buffer.size) {
                val count = input.read(buffer, size, buffer.size - size)
                if (count < 0) break
                check(count > 0)

                size += count
            }
            require(size in 1..256)

            buffer.copyOf(size)
        }
}

internal data class ReserveState(val account: CentralAddressSummary?)

internal enum class ReserveDocument(val stateKey: String) {
    Save("reserveBackupSaveWallet"),
    Restore("reserveBackupRestoreWallet"),
}

internal class ReserveBackupWalletChanged : IllegalStateException()
