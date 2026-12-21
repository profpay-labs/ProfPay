package com.profpay.wallet.backup

import android.net.Uri
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.repository.BackupAccessDenied
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.ActiveWalletManager
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class BackupImportAccess(
    val wallet: ActiveWalletManager.Selection,
    val session: UnlockedSession,
)

internal class BackupImportInterrupted : Exception()
internal class DifferentBackupFile : Exception()

internal class WalletBackupRestore @Inject constructor(
    private val documents: BackupDocuments,
    private val store: WalletBackupStore,
    private val importer: ImportWalletBackup,
    private val wallets: ActiveWalletManager,
    private val lock: AppLockManager,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    class Document internal constructor(
        val access: BackupImportAccess,
        val drive: Boolean,
        val expected: BackupInfo?,
    )

    sealed interface Opened {
        data class Verified(val file: BackupInfo) : Opened
        data class Preview(val inventory: BackupInventory) : Opened
    }

    sealed interface Result {
        data object Restored : Result
        data class MergeRequired(val address: String, val offer: ProfileMergeOffer) : Result
        data object Waiting : Result
        data object Declined : Result
        data class Denied(val error: BackupAccessDenied, val hasReserve: Boolean) : Result
    }

    private sealed interface Draft {
        val access: BackupImportAccess

        class Encrypted(
            override val access: BackupImportAccess,
            val bytes: ByteArray,
            val expected: BackupInfo?,
        ) : Draft

        class Review(override val access: BackupImportAccess, val archive: WalletArchive) : Draft {
            var merge: Merge? = null
        }
    }

    private data class Contents(val wallets: Set<String>, val reserve: Boolean)
    private data class Merge(val offer: ProfileMergeOffer, val contents: Contents, val confirmed: Boolean = false)

    private var picker: Document? = null
    private var draft: Draft? = null
    val hasOpenedArchive: Boolean get() = draft is Draft.Review

    private val accessChanges = combine(wallets.activeWalletSelection, lock.unlockedSession) { wallet, session ->
        session?.let { BackupImportAccess(wallet, it) }
    }

    fun requestDocument(drive: Boolean, expected: BackupInfo?): Boolean {
        if (picker != null) return false
        val session = lock.unlockedSession.value ?: return false

        discardDraft()
        picker = Document(BackupImportAccess(wallets.activeWalletSelection.value, session), drive, expected)
        return true
    }

    fun canLaunchPicker(): Boolean = picker?.access?.let(store::isCurrent) == true

    fun takeDocument(): Document? = picker.also { picker = null }

    fun matchesSelection(document: Document): Boolean = wallets.activeWalletSelection.value === document.access.wallet

    suspend fun readDocument(document: Document, uri: Uri): Boolean {
        // Пока открыт проводник, сессия может закрыться. Разрешение на чтение выдаёт только новый вход
        // для того же выбора кошелька. До этого момента открытого архива в памяти нет.
        val session = combine(wallets.activeWalletSelection, lock.unlockedSession) { wallet, unlocked ->
            if (wallet !== document.access.wallet) throw BackupImportInterrupted()
            unlocked
        }.filterNotNull().first()
        val access = BackupImportAccess(document.access.wallet, session)

        val bytes = whileAuthorized(access) {
            if (document.drive && !documents.isDrive(uri)) throw WrongDrive()
            documents.read(uri)
        }

        store.requireAccess(access)
        draft = Draft.Encrypted(access, bytes, document.expected)
        return document.expected != null
    }

    suspend fun open(password: CharArray): Opened {
        var opened: WalletArchive? = null

        try {
            val source = draft as? Draft.Encrypted ?: throw BackupImportInterrupted()
            whileAuthorized(source.access) {
                opened = WalletArchive.open(source.bytes, password)
            }

            store.requireAccess(source.access)
            if (draft !== source) throw BackupImportInterrupted()

            val archive = checkNotNull(opened)
            val expected = source.expected
            if (expected != null) {
                if (archive.id != expected.id) throw DifferentBackupFile()
                discardDraft()
                return Opened.Verified(expected)
            }

            val inventory = BackupInventory(archive.entries.map { it.item }, archive.reserve?.address)
            draft = Draft.Review(source.access, archive)
            opened = null
            return Opened.Preview(inventory)
        } finally {
            opened?.close()
            password.fill('\u0000')
        }
    }

    fun clearMerge() {
        (draft as? Draft.Review)?.merge = null
    }

    suspend fun restore(selected: Set<String>, reserve: Boolean, confirmation: ProfileMergeOffer? = null): Result? {
        val source = draft as? Draft.Review ?: return null
        val contents = Contents(selected, reserve)
        val merge = source.merge?.takeIf { it.contents == contents }

        if (confirmation != null) {
            if (merge == null || merge.offer !== confirmation || merge.confirmed) return null
            source.merge = merge.copy(confirmed = true)
        } else if (merge != null && !merge.confirmed) {
            return null
        }

        val consent = source.merge?.takeIf { it.contents == contents && it.confirmed }?.offer?.token

        // Пока идёт импорт, архив принадлежит этой корутине. Второе подтверждение не может взять его.
        draft = null
        try {
            val id = whileAuthorized(source.access) {
                importer.restore(source.archive, selected, reserve, consent, source.access)
            }

            store.selectRestoredWallet(id, source.access.wallet)
            return Result.Restored
        } catch (interrupted: BackupImportInterrupted) {
            throw interrupted
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (denied: BackupAccessDenied) {
            store.requireAccess(source.access)
            return Result.Denied(denied, hasReserve = source.archive.reserve != null)
        } catch (required: ProfileMergeRequired) {
            store.requireAccess(source.access)
            source.merge = Merge(required.offer, contents)
            draft = source

            val address = source.archive.entries.first { it.address in selected }.address
            return Result.MergeRequired(address, required.offer)
        } catch (required: ProfileAccessRequired) {
            store.requireAccess(source.access)
            if (required.admission != RestoreAdmission.Waiting) return Result.Declined

            draft = source
            return Result.Waiting
        } catch (failure: Exception) {
            if (!store.isCurrent(source.access)) throw BackupImportInterrupted()

            draft = source
            throw failure
        } finally {
            if (draft !== source) source.archive.close()
        }
    }

    suspend fun observeInvalidation(onInvalidated: () -> Unit) {
        accessChanges.collect {
            val source = draft ?: return@collect
            if (!store.isCurrent(source.access)) {
                discardDraft()
                onInvalidated()
            }
        }
    }

    fun discardDraft() {
        val source = draft
        draft = null
        if (source is Draft.Review) source.archive.close()
    }

    private suspend fun <T> whileAuthorized(access: BackupImportAccess, action: suspend () -> T): T = coroutineScope {
        val invalidation = launch(start = CoroutineStart.UNDISPATCHED) {
            accessChanges.first { !store.isCurrent(access) }
            throw BackupImportInterrupted()
        }

        try {
            withContext(io) {
                store.requireAccess(access)
                action()
            }
        } finally {
            invalidation.cancel()
        }
    }
}
