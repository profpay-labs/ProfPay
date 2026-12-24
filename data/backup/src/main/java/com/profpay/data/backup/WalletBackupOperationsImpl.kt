package com.profpay.data.backup

import android.net.Uri
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.backup.WalletBackupOperations
import com.profpay.core.security.backup.WalletBackupOperations.Document
import com.profpay.core.security.backup.WalletBackupOperations.PreparedBackup
import com.profpay.core.security.lock.WalletDocumentAccess.Session
import com.profpay.data.backup.document.BackupDocuments
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.repository.ProfileMergeOffer
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal class WalletBackupOperationsImpl @Inject constructor(
    private val store: WalletBackupStore,
    private val backups: WalletBackups,
    private val documents: BackupDocuments,
    private val restoration: WalletBackupRestore,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : WalletBackupOperations {
    override suspend fun history() = backups.history()

    override suspend fun saveStatus() = withContext(io) { backups.saveStatus() }

    override suspend fun inventory() = store.inventory()

    override suspend fun prepare(selected: Set<String>, reserve: String?, password: CharArray, automatic: Boolean) =
        withContext(io) { backups.prepare(selected, reserve, password, automatic) }

    override suspend fun save(file: PreparedBackup, targets: List<Uri>, requireDrive: Boolean) =
        withContext(io) { backups.save(file as SealedBackup, targets, requireDrive) to backups.enabled }

    override suspend fun revoke(id: String) = withContext(io) { backups.revoke(id) }

    override suspend fun disableAutoBackup() = withContext(io) { backups.disable() }

    override suspend fun isDrive(uri: Uri) = withContext(io) { documents.isDrive(uri) }

    override val hasOpenedArchive: Boolean get() = restoration.hasOpenedArchive

    override fun prepareDocument(drive: Boolean, expected: BackupInfo?) = restoration.prepareDocument(drive, expected)

    override suspend fun readDocument(document: Document, uri: Uri, session: Session) =
        restoration.readDocument(document, uri, session)

    override suspend fun open(password: CharArray) = restoration.open(password)

    override suspend fun restore(selected: Set<String>, reserve: Boolean, confirmation: ProfileMergeOffer?) =
        restoration.restore(selected, reserve, confirmation)

    override suspend fun observeInvalidation(onInvalidated: () -> Unit) = restoration.observeInvalidation(onInvalidated)

    override fun clearMerge() = restoration.clearMerge()

    override fun discardDraft() = restoration.discardDraft()
}
