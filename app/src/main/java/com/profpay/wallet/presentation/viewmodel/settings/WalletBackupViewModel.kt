package com.profpay.wallet.presentation.viewmodel.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.NetworkError
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.repository.BackupAccessDenied
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.wallet.backup.BackupDocuments
import com.profpay.wallet.backup.BackupImportInterrupted
import com.profpay.wallet.backup.BackupInventory
import com.profpay.wallet.backup.BackupItem
import com.profpay.wallet.backup.DifferentBackupFile
import com.profpay.wallet.backup.DriveBackupDestinationUnavailable
import com.profpay.wallet.backup.ReserveConflict
import com.profpay.wallet.backup.SealedBackup
import com.profpay.wallet.backup.WalletBackupRestore
import com.profpay.wallet.backup.WalletBackupStore
import com.profpay.wallet.backup.WalletBackups
import com.profpay.wallet.backup.WrongDrive
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState
import com.profpay.wallet.security.DocumentAccessExpired
import com.profpay.wallet.security.WalletDocumentAccess
import com.profpay.wallet.security.WalletDocumentAccess.Request
import com.profpay.wallet.security.WalletDocumentAccess.Session
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.crypto.AEADBadTagException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class BackupPage(val title: String) {
    Home("Копии кошельков"), Create("Новая копия"), Password("Пароль копии"),
    Restore("Восстановление"), Unlock("Открыть копию"), Review("Состав копии"),
    Drive("Google Drive"), History("История копий"), Log("Входы по копии"),
    Help("О резервных копиях"), Revoke("Отозвать доступ"), Verify("Проверить копию"),
    Saved("Копия сохранена"), Restored("Доступ восстановлен"), Checked("Копия проверена"),
    Revoked("Доступ отозван"),
}

internal data class BackupState(
    val page: BackupPage = BackupPage.Home,
    val history: BackupHistory? = null,
    val items: List<BackupItem> = emptyList(),
    val selected: Set<String> = emptySet(),
    val reserve: String? = null,
    val includeReserve: Boolean = false,
    val drive: Boolean = false,
    val automatic: Boolean = false,
    val autoEnabled: Boolean = false,
    val paused: Boolean = false,
    val pendingSave: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val file: BackupInfo? = null,
    val merge: WalletCreationState.MergeRequired? = null,
    val waiting: Boolean = false,
) {
    val allSelected: Boolean
        get() = items.isNotEmpty() && items.all { it.address in selected } && (reserve == null || includeReserve)

    val selectedAddressCount: Int
        get() = items.sumOf { if (it.address in selected) it.addressCount else 0 }

    fun selectAll(include: Boolean): BackupState = copy(
        selected = if (include) items.map { it.address }.toSet() else emptySet(),
        includeReserve = include && reserve != null,
    )

    fun toggle(address: String): BackupState {
        if (address == reserve) return copy(includeReserve = !includeReserve)

        val wallets = if (address in selected) selected - address else selected + address

        return copy(selected = wallets)
    }
}

internal class PickBackup(
    val origin: Session,
    val name: String = "",
    val source: WalletBackupRestore.Document? = null,
) {
    val create: Boolean get() = source == null
}

@HiltViewModel
internal class WalletBackupViewModel @Inject constructor(
    private val store: WalletBackupStore,
    private val backups: WalletBackups,
    private val documents: BackupDocuments,
    private val restoration: WalletBackupRestore,
    private val documentAccess: WalletDocumentAccess,
) : ViewModel() {
    private val mutable = MutableStateFlow(BackupState())
    val state = mutable.asStateFlow()
    private val current get() = mutable.value
    private val requests = Channel<PickBackup>(Channel.BUFFERED)
    val picker = requests.receiveAsFlow()

    private val previous = ArrayDeque<BackupPage>()
    private class PreparedCopy(
        val file: SealedBackup,
        val automatic: Boolean,
        val drive: Boolean,
        var session: Session,
        val targets: MutableList<Uri> = mutableListOf(),
    )

    private var prepared: PreparedCopy? = null
    private var pending: PickBackup? = null
    private var launched: Request? = null
    private var started = false

    init {
        viewModelScope.launch {
            restoration.observeInvalidation { returnToRestore(importInterruptedMessage) }
        }
    }

    fun leaveScreen() {
        discardPicker()
        if (restoration.hasOpenedArchive && !current.busy) cancelMerge()
    }

    fun start(restore: Boolean) {
        if (started) return
        started = true

        if (restore) mutable.value = BackupState(page = BackupPage.Restore) else refresh()
    }

    fun refresh() = execute {
        val session = documentAccess.current() ?: throw DocumentAccessExpired()

        documentAccess.whileCurrent(session) {
            val history = withContext(Dispatchers.IO) { backups.history() }
            documentAccess.requireCurrent(session)
            mutable.update { it.copy(history = history) }

            val status = withContext(Dispatchers.IO) { backups.saveStatus() }
            documentAccess.requireCurrent(session)
            mutable.update {
                it.copy(autoEnabled = status.autoEnabled, paused = status.paused, pendingSave = status.pending)
            }
        }
    }

    fun show(page: BackupPage, file: BackupInfo? = null) {
        if (current.busy) return
        navigate(page)
        if (file != null) mutable.update { it.copy(file = file) }
        if (page == BackupPage.History || page == BackupPage.Log) refresh()
    }

    private fun navigate(page: BackupPage) {
        if (current.page != page) previous.addLast(current.page)
        mutable.update { it.copy(page = page, error = null, merge = null, waiting = false) }
    }

    fun back(exit: () -> Unit) {
        if (current.busy) return

        discardPicker()
        if (current.page == BackupPage.Review) {
            restoration.discardDraft()
            mutable.update { it.copy(items = emptyList(), selected = emptySet(), reserve = null) }
        }
        if (current.page in listOf(BackupPage.Unlock, BackupPage.Verify)) restoration.discardDraft()

        val page = previous.removeLastOrNull()
        if (page == null) {
            exit()
            return
        }

        mutable.update { it.copy(page = page, error = null, waiting = false, merge = null) }
    }

    fun home() {
        discardPicker()
        restoration.discardDraft()
        previous.clear()
        mutable.value = BackupState(history = current.history)
        refresh()
    }

    fun create(drive: Boolean = false, automatic: Boolean = false) = execute {
        val contents = withContext(Dispatchers.IO) { store.inventory() }
        check(contents.wallets.isNotEmpty())
        navigate(BackupPage.Create)
        select(contents)
        mutable.update { it.copy(drive = drive, automatic = automatic) }
    }

    private fun select(contents: BackupInventory) {
        mutable.update {
            it.copy(items = contents.wallets, reserve = contents.reserve).selectAll(true)
        }
    }

    fun toggle(address: String) {
        if (current.busy || current.waiting) return

        if (current.page == BackupPage.Review) restoration.clearMerge()
        mutable.update { it.toggle(address) }
    }

    fun toggleAll() {
        if (current.page != BackupPage.Create || current.busy || current.waiting) return

        mutable.update { it.selectAll(!it.allSelected) }
    }

    fun destination(drive: Boolean) {
        if (current.busy) return
        mutable.update { it.copy(drive = drive, automatic = drive && it.automatic) }
    }

    fun disableAuto() = execute {
        withContext(Dispatchers.IO) { backups.disable() }
        mutable.update { it.copy(autoEnabled = false, paused = false) }
    }

    fun choose(drive: Boolean, file: BackupInfo? = null) {
        if (current.busy || pending != null) return
        val origin = documentAccess.current() ?: return
        val source = restoration.prepareDocument(drive, file)

        mutable.update { it.copy(drive = drive, error = null) }
        requestPicker(PickBackup(origin, source = source))
    }

    fun password(value: CharArray) {
        if (current.busy || pending != null) {
            value.fill('\u0000')
            return
        }

        execute {
            try {
                if (current.page == BackupPage.Password) {
                    val session = documentAccess.current() ?: throw DocumentAccessExpired()
                    val state = current
                    val reserve = state.reserve.takeIf { state.includeReserve }
                    val file = documentAccess.whileCurrent(session) {
                        withContext(Dispatchers.IO) {
                            backups.prepare(state.selected, reserve, value, state.automatic)
                        }
                    }

                    prepared = PreparedCopy(file, state.automatic, state.drive, session)
                    nextDocument()
                } else {
                    unlock(value)
                }
            } finally {
                value.fill('\u0000')
            }
        }
    }

    private suspend fun unlock(password: CharArray) {
        when (val opened = restoration.open(password)) {
            is WalletBackupRestore.Opened.Verified -> {
                mutable.update { it.copy(file = opened.file) }
                navigate(BackupPage.Checked)
            }

            is WalletBackupRestore.Opened.Preview -> {
                select(opened.inventory)
                navigate(BackupPage.Review)
            }
        }
    }

    fun documentLaunched(pick: PickBackup): Request? {
        if (pending !== pick || launched != null) return null

        val request = documentAccess.begin(pick.origin)
        if (request == null) {
            discardPicker()
            if (pick.create) mutable.update { it.copy(error = saveInterruptedMessage) }
            else returnToRestore(importInterruptedMessage)
        }

        launched = request
        return request
    }

    fun pickerFailed(pick: PickBackup, request: Request) {
        documentAccess.cancel(request)
        if (pending !== pick || launched !== request) return

        discardPicker()
        mutable.update { it.copy(error = "Не удалось открыть системный выбор файла.") }
    }

    fun documentReturned(pick: PickBackup, request: Request, uri: Uri?) {
        if (pending !== pick || launched !== request) return

        pending = null
        launched = null

        if (!documentAccess.returned(request)) {
            prepared = null
            if (pick.create) mutable.update { it.copy(error = saveInterruptedMessage) }
            else returnToRestore(importInterruptedMessage)
            return
        }

        if (uri == null) {
            prepared = null
            return
        }

        execute {
            try {
                val session = documentAccess.awaitSession(request)
                if (pick.create) {
                    val copy = prepared ?: throw DocumentAccessExpired()
                    saveDocument(copy, session, uri)
                } else if (current.page in listOf(BackupPage.Restore, BackupPage.Drive, BackupPage.History)) {
                    val verifying = restoration.readDocument(checkNotNull(pick.source), uri, session)
                    navigate(if (verifying) BackupPage.Verify else BackupPage.Unlock)
                }
            } catch (_: DocumentAccessExpired) {
                prepared = null
                if (pick.create) mutable.update { it.copy(error = saveInterruptedMessage) }
                else returnToRestore(importInterruptedMessage)
            }
        }
    }

    private fun nextDocument() {
        val copy = checkNotNull(prepared)
        val id = copy.file.registration.id.take(8)
        val suffix = if (copy.automatic) "-${copy.targets.size + 1}" else ""

        requestPicker(PickBackup(copy.session, name = "ProfPay-$id$suffix.ppwallet"))
    }

    private fun requestPicker(pick: PickBackup) {
        pending = pick
        if (requests.trySend(pick).isFailure) discardPicker()
    }

    private fun discardPicker() {
        launched?.let(documentAccess::cancel)
        launched = null
        pending = null
        prepared = null
    }

    private suspend fun saveDocument(copy: PreparedCopy, session: Session, uri: Uri) {
        if (copy.automatic && copy.targets.size < 2) {
            if (!documents.isDrive(uri)) throw WrongDrive()
            check(uri !in copy.targets)
            copy.targets.add(uri)
            copy.session = session
            nextDocument()
            return
        }

        copy.targets.add(uri)
        try {
            val (history, enabled) = documentAccess.whileCurrent(session) {
                withContext(Dispatchers.IO) {
                    backups.save(copy.file, copy.targets.toList(), copy.drive) to backups.enabled
                }
            }
            mutable.update { it.copy(history = history, autoEnabled = enabled, pendingSave = false) }
            navigate(BackupPage.Saved)
        } finally {
            prepared = null
        }
    }

    fun restore() = restoreSelected()

    private fun restoreSelected(confirmation: ProfileMergeOffer? = null) = execute {
        if (current.page != BackupPage.Review || current.selected.isEmpty()) return@execute
        if (current.merge != null && confirmation == null) return@execute

        mutable.update { it.copy(merge = null) }
        when (val result = restoration.restore(current.selected, current.includeReserve, confirmation)) {
            WalletBackupRestore.Result.Restored -> {
                previous.clear()
                navigate(BackupPage.Restored)
            }

            is WalletBackupRestore.Result.Denied -> {
                returnToRestore(backupAccessMessage(result.error, result.hasReserve))
            }

            is WalletBackupRestore.Result.MergeRequired -> {
                val prompt = WalletCreationState.MergeRequired(result.address, result.offer)
                mutable.update { it.copy(merge = prompt, waiting = false) }
            }

            WalletBackupRestore.Result.Waiting -> mutable.update { it.copy(waiting = true) }
            WalletBackupRestore.Result.Declined -> {
                returnToRestore("Объединение отклонено. Кошельки не импортированы.")
            }
            null -> Unit
        }
    }

    fun confirmMerge(prompt: WalletCreationState.MergeRequired) {
        if (prompt !== current.merge || current.busy) return
        restoreSelected(prompt.offer)
    }

    fun cancelMerge() {
        if (!current.busy) returnToRestore()
    }

    private fun returnToRestore(error: String? = null) {
        restoration.discardDraft()

        // После закрытия архива не возвращаемся к его паролю по кнопке «Назад».
        val restore = previous.lastIndexOf(BackupPage.Restore)
        previous.subList(restore.coerceAtLeast(0), previous.size).clear()

        mutable.update {
            it.copy(
                page = BackupPage.Restore,
                error = error,
                merge = null,
                waiting = false,
                file = null,
                drive = false,
                items = emptyList(),
                selected = emptySet(),
                reserve = null,
                includeReserve = false,
            )
        }
    }

    fun revoke() = execute {
        val file = checkNotNull(current.file)
        val result = withContext(Dispatchers.IO) { backups.revoke(file.id) }
        mutable.update { it.copy(history = result) }
        navigate(BackupPage.Revoked)
    }

    private fun execute(action: suspend () -> Unit) {
        if (current.busy) return
        mutable.update { it.copy(busy = true, error = null) }

        viewModelScope.launch {
            try {
                action()
            } catch (_: BackupImportInterrupted) {
                returnToRestore(importInterruptedMessage)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutable.update { it.copy(error = message(error, it.page)) }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    private fun backupAccessMessage(denied: BackupAccessDenied, hasReserve: Boolean): String {
        val reason = if (denied.revocationConfirmed) {
            "Доступ по этой копии отозван. Кошельки не удалены."
        } else {
            "Не удалось войти по этой копии. Возможно, доступ к ней отозван."
        }

        val guidance = "$reason Выберите другую копию или создайте новую на устройстве с доступом к кошельку."
        if (!hasReserve) return guidance

        return "$guidance При восстановлении по seed-фразе для Системного TRX понадобится файл .pptrx."
    }

    private fun message(error: Exception, page: BackupPage): String = when {
        error is DocumentAccessExpired -> saveInterruptedMessage
        error is WrongDrive -> "Выберите Google Drive в боковом меню системного проводника."
        error is DriveBackupDestinationUnavailable -> "Файл на Google Диске изменён или недоступен. Выберите новые файлы."
        error is DifferentBackupFile -> "Выбран другой файл. Откройте копию из этой записи."
        error is ReserveConflict -> "На устройстве другой Системный TRX. Снимите отметку, чтобы сохранить его."
        error is AEADBadTagException -> "Пароль не подошёл или файл повреждён. Проверьте пароль и попробуйте ещё раз."
        error is NetworkError.HttpError && error.isForbidden ->
            "Нет разрешения. Проверьте доверенное устройство и статус копии."
        error is NetworkError && page == BackupPage.Password ->
            "Сохранение не подтверждено. Проверьте историю копий перед использованием файла."
        error is NetworkError -> "Не удалось связаться с ProfPay. Проверьте соединение и повторите попытку."
        error is SecurityException -> "Нет доступа к файлу. Выберите его заново."
        page == BackupPage.Unlock || page == BackupPage.Verify -> "Не удалось открыть файл. Проверьте пароль и формат .ppwallet."
        page == BackupPage.Password -> "Не удалось подтвердить сохранение. Проверьте историю копий и доступ к файлу."
        error is IOException -> "Не удалось прочитать или записать файл. Проверьте доступ к хранилищу."
        page == BackupPage.Review -> "Восстановление не завершено. Проверьте доступ к профилю и повторите попытку."
        else -> "Не удалось загрузить данные. Повторите попытку."
    }

    override fun onCleared() {
        restoration.discardDraft()
        discardPicker()
    }

    private companion object {
        const val importInterruptedMessage = "Импорт прерван. Выберите файл заново."
        const val saveInterruptedMessage = "Сохранение прервано. Откройте выбор файла заново."
    }
}
