package com.profpay.wallet.presentation.viewmodel.settings

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.repository.BackupAccessDenied
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.wallet.backup.BackupDocuments
import com.profpay.wallet.backup.BackupInventory
import com.profpay.wallet.backup.BackupItem
import com.profpay.wallet.backup.ImportWalletBackup
import com.profpay.wallet.backup.ReserveConflict
import com.profpay.wallet.backup.SealedBackup
import com.profpay.wallet.backup.WalletArchive
import com.profpay.wallet.backup.WalletBackupStore
import com.profpay.wallet.backup.WalletBackups
import com.profpay.wallet.backup.WrongDrive
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.crypto.AEADBadTagException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

internal data class PickBackup(val create: Boolean, val name: String = "")

@HiltViewModel
internal class WalletBackupViewModel @Inject constructor(
    private val store: WalletBackupStore,
    private val backups: WalletBackups,
    private val documents: BackupDocuments,
    private val importer: ImportWalletBackup,
    private val lock: AppLockManager,
) : ViewModel() {
    private val mutable = MutableStateFlow(BackupState())
    val state = mutable.asStateFlow()
    private val current get() = mutable.value
    private val requests = Channel<PickBackup>(Channel.BUFFERED)
    val picker = requests.receiveAsFlow()

    private val previous = ArrayDeque<BackupPage>()
    private val targets = mutableListOf<Uri>()
    private var prepared: SealedBackup? = null
    private var encrypted: ByteArray? = null
    private var archive: WalletArchive? = null
    private var consent: String? = null
    private var started = false
    private var verify: BackupInfo? = null

    init {
        viewModelScope.launch {
            lock.isLocked.collect { locked ->
                if (locked && archive != null && !current.busy) {
                    forgetArchive()
                    previous.clear()
                    mutable.value = BackupState(page = BackupPage.Restore)
                }
            }
        }
    }

    fun leaveScreen() {
        if (archive != null && !current.busy) cancelMerge()
    }

    fun start(restore: Boolean) {
        if (started) return
        started = true

        if (restore) mutable.value = BackupState(page = BackupPage.Restore) else refresh()
    }

    fun refresh() = execute {
        val (history, settings) = withContext(Dispatchers.IO) {
            backups.history() to (backups.enabled to backups.paused)
        }
        mutable.update { it.copy(autoEnabled = settings.first, paused = settings.second) }
        mutable.update { it.copy(history = history) }
    }

    fun show(page: BackupPage, file: BackupInfo? = null) {
        if (current.busy) return
        navigate(page)
        if (file != null) mutable.update { it.copy(file = file) }
    }

    private fun navigate(page: BackupPage) {
        if (current.page != page) previous.addLast(current.page)
        mutable.update { it.copy(page = page, error = null, merge = null, waiting = false) }
    }

    fun back(exit: () -> Unit) {
        if (current.busy) return
        if (current.page == BackupPage.Review) {
            forgetArchive()
            mutable.update { it.copy(items = emptyList(), selected = emptySet(), reserve = null) }
        }
        if (current.page in listOf(BackupPage.Unlock, BackupPage.Verify)) encrypted = null
        val page = previous.removeLastOrNull()
        if (page == null) {
            exit()
            return
        }

        mutable.update { it.copy(page = page, error = null, waiting = false, merge = null) }
    }

    fun home() {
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

        consent = null
        mutable.update { it.toggle(address) }
    }

    fun toggleAll() {
        if (current.page != BackupPage.Create || current.busy || current.waiting) return

        consent = null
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
        if (current.busy) return
        verify = file
        mutable.update { it.copy(drive = drive, error = null) }
        requests.trySend(PickBackup(create = false))
    }

    fun password(value: CharArray) {
        if (current.busy) {
            value.fill('\u0000')
            return
        }

        execute {
            try {
                if (current.page == BackupPage.Password) {
                    val reserve = current.reserve.takeIf { current.includeReserve }
                    prepared = withContext(Dispatchers.IO) {
                        backups.prepare(current.selected, reserve, value, current.automatic)
                    }
                    targets.clear()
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
        val input = checkNotNull(encrypted)
        val opened = withContext(Dispatchers.IO) { WalletArchive.open(input, password) }
        try {
            store.requireAccess()
            val expected = verify
            if (expected != null) {
                if (expected.id != opened.id) throw DifferentFile()

                encrypted = null
                mutable.update { it.copy(file = expected) }
                navigate(BackupPage.Checked)
            } else {
                select(BackupInventory(opened.entries.map { it.item }, opened.reserve?.address))
                archive = opened
                navigate(BackupPage.Review)
            }
        } finally {
            if (archive !== opened) opened.close()
        }
    }

    fun documentLaunched() = lock.documentLaunched(SystemClock.elapsedRealtime())

    fun pickerFailed() {
        lock.cancelDocumentReturn()
        prepared = null
        targets.clear()
        mutable.update { it.copy(error = "Не удалось открыть системный выбор файла.") }
    }

    private fun nextDocument() {
        val id = checkNotNull(prepared).registration.id.take(8)
        val suffix = if (current.automatic) "-${targets.size + 1}" else ""
        requests.trySend(PickBackup(true, "ProfPay-$id$suffix.ppwallet"))
    }

    fun documentReturned(uri: Uri?) {
        lock.documentReturned()
        if (uri == null) {
            prepared = null
            targets.clear()
            return
        }

        val file = prepared
        if (file == null && current.page !in listOf(BackupPage.Restore, BackupPage.Drive, BackupPage.History)) return

        execute {
            // Результат проводника может прийти до onResume и разблокировки текущего профиля.
            if (lock.requiresUnlock()) lock.isLocked.first { !it }
            if (file != null) {
                saveDocument(file, uri)
            } else {
                encrypted = withContext(Dispatchers.IO) {
                    if (current.drive && !documents.isDrive(uri)) throw WrongDrive()
                    documents.read(uri)
                }
                navigate(if (verify == null) BackupPage.Unlock else BackupPage.Verify)
            }
        }
    }

    private suspend fun saveDocument(file: SealedBackup, uri: Uri) {
        if (current.automatic && targets.size < 2) {
            if (!documents.isDrive(uri)) throw WrongDrive()
            check(uri !in targets)
            targets.add(uri)
            nextDocument()
            return
        }

        targets.add(uri)
        try {
            val (history, enabled) = withContext(Dispatchers.IO) {
                backups.save(file, targets.toList(), current.drive) to backups.enabled
            }
            mutable.update { it.copy(history = history, autoEnabled = enabled) }
            navigate(BackupPage.Saved)
        } finally {
            targets.clear()
            prepared = null
        }
    }

    fun restore() = execute {
        val source = checkNotNull(archive)
        val selected = current.selected
        val reserve = current.includeReserve
        mutable.update { it.copy(merge = null) }

        try {
            withContext(Dispatchers.IO) { importer.restore(source, selected, reserve, consent) }
            forgetArchive()
            encrypted = null
            previous.clear()
            navigate(BackupPage.Restored)
        } catch (denied: BackupAccessDenied) {
            returnToRestore(backupAccessMessage(denied, hasReserve = source.reserve != null))
        } catch (required: ProfileMergeRequired) {
            consent = null
            val address = source.entries.first { it.address in selected }.address
            val prompt = WalletCreationState.MergeRequired(address, required.offer)
            mutable.update { it.copy(merge = prompt, waiting = false) }
        } catch (required: ProfileAccessRequired) {
            if (required.admission == RestoreAdmission.Waiting) {
                mutable.update { it.copy(waiting = true) }
            } else {
                returnToRestore("Объединение отклонено. Кошельки не импортированы.")
            }
        }
    }

    fun confirmMerge(prompt: WalletCreationState.MergeRequired) {
        if (prompt !== current.merge || current.busy) return
        consent = prompt.offer.token
        restore()
    }

    fun cancelMerge() = returnToRestore()

    private fun returnToRestore(error: String? = null) {
        forgetArchive()
        encrypted = null
        verify = null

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
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutable.update { it.copy(error = message(error, it.page)) }
            } finally {
                if (archive != null && lock.isLocked.value) {
                    forgetArchive()
                    previous.clear()
                    mutable.value = BackupState(page = BackupPage.Restore)
                }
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
        error is WrongDrive -> "Выберите Google Drive в боковом меню системного проводника."
        error is DifferentFile -> "Выбран другой файл. Откройте копию из этой записи."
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

    private fun forgetArchive() {
        archive?.close()
        archive = null
        consent = null
    }

    override fun onCleared() {
        forgetArchive()
        prepared = null
        encrypted = null
    }

    private class DifferentFile : Exception()
}
