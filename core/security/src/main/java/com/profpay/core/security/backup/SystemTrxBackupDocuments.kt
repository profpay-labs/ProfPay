package com.profpay.core.security.backup

import android.net.Uri
import com.profpay.domain.wallet.usecase.SystemTrxOperations.BackupRequest

interface SystemTrxBackupDocuments {
    suspend fun save(request: BackupRequest, uri: Uri)
    suspend fun restore(request: BackupRequest, uri: Uri)
}
