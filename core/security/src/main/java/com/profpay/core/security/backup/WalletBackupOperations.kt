package com.profpay.core.security.backup

import android.net.Uri
import com.profpay.core.security.lock.WalletDocumentAccess.Session
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.repository.BackupAccessDenied
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.wallet.model.BackupInventory
import com.profpay.domain.wallet.model.BackupSaveStatus

interface WalletBackupOperations {
    interface PreparedBackup {
        val id: String
    }

    class Document(val drive: Boolean, val expected: BackupInfo?)

    sealed interface Opened {
        data class Verified(val file: BackupInfo) : Opened
        data class Preview(val inventory: BackupInventory) : Opened
    }

    sealed interface RestoreResult {
        data object Restored : RestoreResult
        data class MergeRequired(val address: String, val offer: ProfileMergeOffer) : RestoreResult
        data object Waiting : RestoreResult
        data object Declined : RestoreResult
        data class Denied(val error: BackupAccessDenied, val hasReserve: Boolean) : RestoreResult
    }

    suspend fun history(): BackupHistory
    suspend fun saveStatus(): BackupSaveStatus
    suspend fun inventory(): BackupInventory

    suspend fun prepare(selected: Set<String>, reserve: String?, password: CharArray, automatic: Boolean): PreparedBackup
    suspend fun save(file: PreparedBackup, targets: List<Uri>, requireDrive: Boolean): Pair<BackupHistory, Boolean>
    suspend fun revoke(id: String): BackupHistory
    suspend fun disableAutoBackup()
    suspend fun isDrive(uri: Uri): Boolean

    val hasOpenedArchive: Boolean
    fun prepareDocument(drive: Boolean, expected: BackupInfo?): Document
    suspend fun readDocument(document: Document, uri: Uri, session: Session): Boolean
    suspend fun open(password: CharArray): Opened
    suspend fun restore(selected: Set<String>, reserve: Boolean, confirmation: ProfileMergeOffer?): RestoreResult?
    suspend fun observeInvalidation(onInvalidated: () -> Unit)
    fun clearMerge()
    fun discardDraft()
}
