package com.profpay.domain.wallet.usecase

import com.profpay.domain.wallet.model.local.CentralAddressSummary
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow

interface SystemTrxOperations {
    interface BackupRequest

    fun observeSummary(): Flow<CentralAddressSummary?>

    suspend fun createReserve()

    fun beginDocument(): BackupRequest?

    fun documentReturned(request: BackupRequest): Boolean

    fun documentCancelled(request: BackupRequest)

    suspend fun saveBackup(
        request: BackupRequest,
        openOutput: () -> OutputStream?,
        openInput: () -> InputStream?,
    )

    suspend fun restoreBackup(request: BackupRequest, openInput: () -> InputStream?)
}
