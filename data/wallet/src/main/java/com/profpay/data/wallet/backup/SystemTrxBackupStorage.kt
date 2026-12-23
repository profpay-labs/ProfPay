package com.profpay.data.wallet.backup

import android.content.Context
import android.net.Uri
import com.profpay.core.security.backup.SystemTrxBackupDocuments
import com.profpay.domain.wallet.usecase.SystemTrxOperations
import com.profpay.domain.wallet.usecase.SystemTrxOperations.BackupRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class SystemTrxBackupStorage @Inject constructor(
    private val operations: SystemTrxOperations,
    @ApplicationContext context: Context,
) : SystemTrxBackupDocuments {
    private val resolver = context.contentResolver

    override suspend fun save(request: BackupRequest, uri: Uri) =
        operations.saveBackup(
            request = request,
            openOutput = { resolver.openOutputStream(uri, "wt") },
            openInput = { resolver.openInputStream(uri) },
        )

    override suspend fun restore(request: BackupRequest, uri: Uri) =
        operations.restoreBackup(request) { resolver.openInputStream(uri) }
}
