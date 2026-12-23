package com.profpay.data.wallet.operation

import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.DocumentAccessExpired
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.usecase.SystemTrxOperations
import com.profpay.domain.wallet.usecase.SystemTrxOperations.BackupRequest
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class SystemTrxOperation @Inject constructor(
    private val repository: CentralAddressLocalRepository,
    private val lock: AppLockManager,
    private val documentAccess: WalletDocumentAccess,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SystemTrxOperations {
    private class AuthorizedRequest(val document: WalletDocumentAccess.Request) : BackupRequest

    override fun observeSummary() = repository.observeSummary()

    override suspend fun createReserve() = withContext(ioDispatcher) {
        check(!lock.requiresUnlock())
        repository.create()
    }

    override fun beginDocument(): BackupRequest? {
        val session = documentAccess.current()?.takeIf { it.selection.walletId > 0 } ?: return null

        return documentAccess.begin(session)?.let(::AuthorizedRequest)
    }

    override fun documentReturned(request: BackupRequest): Boolean {
        val document = (request as? AuthorizedRequest)?.document ?: return false

        return documentAccess.returned(document)
    }

    override fun documentCancelled(request: BackupRequest) {
        val document = (request as? AuthorizedRequest)?.document ?: return

        documentAccess.cancel(document)
    }

    override suspend fun saveBackup(
        request: BackupRequest,
        openOutput: () -> OutputStream?,
        openInput: () -> InputStream?,
    ) = withDocumentSession(request) { session ->
        val walletId = session.selection.walletId
        val data = repository.exportBackup(walletId)

        documentAccess.requireCurrent(session)
        checkNotNull(openOutput()).use { it.write(data) }

        val saved = readBackup(openInput)
        check(saved.contentEquals(data))

        documentAccess.requireCurrent(session)
        repository.verifyBackup(walletId, saved)
    }

    override suspend fun restoreBackup(request: BackupRequest, openInput: () -> InputStream?) =
        withDocumentSession(request) { session ->
            val data = readBackup(openInput)

            documentAccess.requireCurrent(session)
            repository.restoreBackup(session.selection.walletId, data)
        }

    private suspend fun withDocumentSession(
        request: BackupRequest,
        action: suspend (WalletDocumentAccess.Session) -> Unit,
    ) {
        val document = (request as? AuthorizedRequest)?.document ?: throw DocumentAccessExpired()
        val session = documentAccess.awaitSession(document)

        documentAccess.whileCurrent(session) {
            withContext(ioDispatcher) { action(session) }
        }
    }

    private fun readBackup(openInput: () -> InputStream?): ByteArray =
        checkNotNull(openInput()).use { input ->
            val buffer = ByteArray(MAX_BACKUP_BYTES + 1)
            var size = 0

            while (size < buffer.size) {
                val count = input.read(buffer, size, buffer.size - size)
                if (count < 0) break
                check(count > 0)

                size += count
            }

            require(size in 1..MAX_BACKUP_BYTES)

            buffer.copyOf(size)
        }

    private companion object {
        const val MAX_BACKUP_BYTES = 256
    }
}
