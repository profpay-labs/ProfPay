package com.profpay.wallet.presentation.viewmodel.wallet

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.security.WalletDocumentAccess
import com.profpay.wallet.security.WalletDocumentAccess.Request
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class WalletSystemTRXScreenViewModel @Inject internal constructor(
    private val repository: CentralAddressLocalRepository,
    private val lock: AppLockManager,
    private val documentAccess: WalletDocumentAccess,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    internal val reserve = repository.observeSummary()
        .map(::ReserveState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    internal fun beginDocument(): Request? {
        val session = documentAccess.current()?.takeIf { it.selection.walletId > 0 } ?: return null

        return documentAccess.begin(session)
    }

    internal fun documentReturned(request: Request) = documentAccess.returned(request)

    internal fun documentCancelled(request: Request) = documentAccess.cancel(request)

    suspend fun createReserve() = withContext(ioDispatcher) {
        check(!lock.requiresUnlock())
        repository.create()
    }

    internal suspend fun saveBackup(
        resolver: ContentResolver,
        uri: Uri,
        request: Request,
    ) {
        val session = documentAccess.awaitSession(request)
        documentAccess.whileCurrent(session) {
            withContext(ioDispatcher) {
                val walletId = session.selection.walletId
                val data = repository.exportBackup(walletId)

                documentAccess.requireCurrent(session)
                checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(data) }

                val saved = readBackup(resolver, uri)
                check(saved.contentEquals(data))

                documentAccess.requireCurrent(session)
                repository.verifyBackup(walletId, saved)
            }
        }
    }

    internal suspend fun restoreBackup(resolver: ContentResolver, uri: Uri, request: Request) {
        val session = documentAccess.awaitSession(request)
        documentAccess.whileCurrent(session) {
            withContext(ioDispatcher) {
                val data = readBackup(resolver, uri)

                documentAccess.requireCurrent(session)
                repository.restoreBackup(session.selection.walletId, data)
            }
        }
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
