package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.shared.rememberDocumentLauncher
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.ProfileMergeSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceNote
import com.profpay.wallet.presentation.ui.feature.settings.RecoveryPasswordField
import com.profpay.wallet.presentation.ui.feature.settings.SettingsBackBar
import com.profpay.wallet.presentation.viewmodel.settings.BackupPage
import com.profpay.wallet.presentation.viewmodel.settings.BackupState
import com.profpay.wallet.presentation.viewmodel.settings.WalletBackupViewModel

@Composable
internal fun WalletBackupScreen(
    restoreOnly: Boolean,
    onBack: () -> Unit,
    onSeed: () -> Unit,
    onRestored: () -> Unit,
    viewModel: WalletBackupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val create = rememberDocumentLauncher(ActivityResultContracts.CreateDocument("application/octet-stream"))
    val open = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())

    DisposableEffect(viewModel) {
        onDispose { viewModel.leaveScreen() }
    }

    LaunchedEffect(viewModel, lifecycle) {
        viewModel.start(restoreOnly)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.picker.collect { pick ->
                val request = viewModel.documentLaunched(pick) ?: return@collect
                val abandoned = { viewModel.pickerFailed(pick, request) }

                try {
                    if (pick.create) {
                        create.launch(pick.name, abandoned) { viewModel.documentReturned(pick, request, it) }
                    } else {
                        open.launch(arrayOf("*/*"), abandoned) { viewModel.documentReturned(pick, request, it) }
                    }
                } catch (_: ActivityNotFoundException) {
                    viewModel.pickerFailed(pick, request)
                } catch (_: SecurityException) {
                    viewModel.pickerFailed(pick, request)
                }
            }
        }
    }

    fun back() {
        when (state.page) {
            BackupPage.Restored -> onRestored()
            BackupPage.Saved, BackupPage.Revoked, BackupPage.Checked -> viewModel.home()
            else -> viewModel.back(onBack)
        }
    }

    BackHandler { back() }
    SecurityFrame(
        header = {
            BackupHeader(state, onBack = ::back, onHelp = { viewModel.show(BackupPage.Help) })
        },
    ) { _, _, inset ->
        AnimatedContent(
            targetState = state,
            contentKey = { it.page },
            transitionSpec = {
                (fadeIn(tween(190)) + slideInHorizontally(tween(240)) { it / 12 }) togetherWith fadeOut(tween(125))
            },
            label = "Экраны резервных копий",
        ) { screen ->
            // Журнал прокручивается сам. У остальных страниц своя позиция прокрутки на время перехода.
            val journal = screen.page == BackupPage.Log
            val layout = if (journal) {
                Modifier.fillMaxWidth().padding(horizontal = inset)
            } else {
                val scroll = rememberScrollState()

                LaunchedEffect(screen.error) {
                    if (screen.page == BackupPage.Restore && screen.error != null) scroll.animateScrollTo(0)
                }

                Modifier.securityScroll(scroll, inset)
            }

            Column(
                modifier = layout.imePadding(),
                verticalArrangement = Arrangement.spacedBy(if (compactBackupLayout) 8.dp else 12.dp),
            ) {
                if (!journal && screen.page != BackupPage.Unlock && screen.error != null) {
                    DeviceNote(screen.error, warning = true)
                }

                if (screen.pendingSave && screen.page in listOf(BackupPage.Home, BackupPage.Drive, BackupPage.History)) {
                    DeviceNote("Сохранение копии ещё не завершено. ProfPay продолжит с последнего шага.")
                }

                BackupContent(screen, viewModel, onSeed, ::back)
            }
        }
    }

    state.merge?.let { prompt ->
        ProfileMergeSheet(prompt, onConfirm = { viewModel.confirmMerge(prompt) }, onCancel = viewModel::cancelMerge)
    }
}

@Composable
internal fun BackupHeader(state: BackupState, onBack: () -> Unit, onHelp: () -> Unit) {
    val showHelp = state.page != BackupPage.Help && state.page != BackupPage.Restored
    val focus = LocalFocusManager.current
    var showPageHelp by remember(state.page) { mutableStateOf(false) }

    fun more() {
        showPageHelp = false
        onHelp()
    }

    Box(Modifier.fillMaxWidth()) {
        SettingsBackBar(state.page.title, onBack, MaterialTheme.colorScheme.onBackground)

        if (showHelp && LocalConnection.current.issue == null) {
            IconButton(
                onClick = {
                    when (state.page) {
                        BackupPage.Unlock -> {
                            focus.clearFocus()
                            showPageHelp = true
                        }

                        BackupPage.Create, BackupPage.Log, BackupPage.Password -> showPageHelp = true
                        else -> onHelp()
                    }
                },
                enabled = !state.busy,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
            ) {
                Icon(painterResource(R.drawable.pp_smart_help), "Помощь", Modifier.size(22.dp))
            }
        }
    }

    if (state.busy && state.page != BackupPage.Unlock) LinearProgressIndicator(Modifier.fillMaxWidth())

    if (showPageHelp && state.page == BackupPage.Log) {
        BackupLogHelpSheet(onDismiss = { showPageHelp = false }, onMore = ::more)
    } else if (showPageHelp && state.page == BackupPage.Password) {
        BackupPasswordHelp(onDismiss = { showPageHelp = false }, onMore = ::more)
    } else if (showPageHelp && state.page == BackupPage.Unlock) {
        BackupUnlockSheet(UnlockHelp.Password, onDismiss = { showPageHelp = false })
    } else if (showPageHelp) {
        DeviceAccessSheet("Что войдёт в копию", onDismiss = { showPageHelp = false }) {
            Text("Отметьте один или несколько кошельков. В копию войдут все их адреса.")
            if (state.reserve != null) {
                Text("Отдельный ключ Системного TRX можно включить независимо от кошельков.")
            }

            val storage = when {
                state.automatic -> "Подтвердите создание трёх файлов на Google Диске."
                state.drive -> "В проводнике выберите Google Диск."
                else -> "В проводнике выберите папку для файла .ppwallet."
            }
            Text("$storage Для восстановления понадобятся файл и пароль.")

            BackupAction("Понятно", enabled = true) { showPageHelp = false }
            Link("О резервных копиях", ::more)
        }
    }
}

@Composable
private fun BackupContent(
    state: BackupState,
    model: WalletBackupViewModel,
    onSeed: () -> Unit,
    done: () -> Unit,
) {
    val enabled = !state.busy

    when (state.page) {
        BackupPage.Home -> BackupHome(state, { model.create() }, { model.show(it) }, model::refresh)

        BackupPage.Create -> CreateBackupContent(
            state = state,
            onToggle = model::toggle,
            onToggleAll = model::toggleAll,
            onDestination = model::destination,
            onContinue = { model.show(BackupPage.Password) },
        )

        BackupPage.Review -> {
            BackupGroup("Что восстановить") {
                state.items.forEach { item ->
                    val hint = item.address.take(6) + "…" + item.address.takeLast(4)
                    BackupRow(
                        R.drawable.pp_wallet, item.name, "$hint · Адресов — ${item.addressCount}",
                        selected = item.address in state.selected,
                    ) { model.toggle(item.address) }
                }
                state.reserve?.let { address ->
                    BackupRow(R.drawable.pp_vault, "Системный TRX", "Отдельный ключ", state.includeReserve) {
                        model.toggle(address)
                    }
                }
            }

            DeviceNote("Для импорта из другого профиля потребуется согласие на объединение. Можно отказаться.")
            if (state.waiting) {
                DeviceNote("Разрешите объединение на доверенном устройстве, затем проверьте ответ.", warning = true)
            }

            val button = if (state.waiting) "Проверить ответ" else "Восстановить"
            BackupAction(button, enabled && state.selected.isNotEmpty(), onClick = model::restore)
        }

        BackupPage.Password, BackupPage.Unlock, BackupPage.Verify -> {
            BackupPassword(state, model::password) {
                if (state.page == BackupPage.Password) done() else model.show(BackupPage.Help)
            }
        }

        BackupPage.Restore -> {
            BackupIntro("Откуда восстановить?", "Для файла .ppwallet понадобится пароль, который вы задали при сохранении.")
            BackupGroup {
                BackupRow(R.drawable.pp_settings_file, "Выбрать файл", "На телефоне или в облаке") { model.choose(false) }
                BackupRow(R.drawable.pp_drive, "Google Drive", "Выберите Диск в проводнике") { model.choose(true) }
            }
            BackupGroup("Другие способы") {
                BackupRow(R.drawable.pp_key, "Ввести seed-фразу", "Подтверждение входа или .ppprofile", onClick = onSeed)
            }
        }

        BackupPage.Drive -> DriveBackupContent(
            state = state,
            onSave = { model.create(drive = true) },
            onRestore = { model.choose(drive = true) },
            onConfigure = { model.create(drive = true, automatic = true) },
            onDisable = model::disableAuto,
            onHistory = { model.show(BackupPage.History) },
        )

        BackupPage.History -> {
            val files = state.history?.backups.orEmpty()
            if (files.isEmpty()) {
                DeviceNote(if (state.history == null) "История пока недоступна." else "Копий пока нет.")
            } else {
                BackupGroup("Последние версии") {
                    files.forEach { file ->
                        val storage = if (file.storage == "DRIVE") R.drawable.pp_drive else R.drawable.pp_settings_file
                        val status = if (file.revoked) "Вход отозван" else "Проверить файл"
                        BackupRow(storage, date(file.createdAt), "$status · ${file.id.take(8)}") {
                            model.choose(false, file)
                        }
                    }
                }
            }

            BackupGroup("Управление") {
                BackupRow(R.drawable.pp_settings_lock, "Изменить пароль", "Создать новую копию с другим паролем") {
                    model.create()
                }
                BackupRow(R.drawable.pp_shield, "Входы по копии", "Проверить устройства") { model.show(BackupPage.Log) }
                files.filterNot { it.revoked }.forEach { file ->
                    BackupRow(R.drawable.pp_delete, "Отозвать доступ", "${date(file.createdAt)} · ${file.id.take(8)}") {
                        model.show(BackupPage.Revoke, file)
                    }
                }
            }
            DeviceNote("Новый пароль действует только для новой копии. Старый файл можно отозвать отдельно.")
            Link("Обновить историю", model::refresh)
        }

        BackupPage.Log -> BackupLogContent(state, onRefresh = model::refresh)

        BackupPage.Revoke -> {
            BackupIntro("Отозвать доступ?", "Копия ${state.file?.id?.take(8)} больше не подтвердит вход в ProfPay.")
            DeviceNote(
                "Ключи внутри файла останутся действительными. Если кто-то получил файл и пароль, переведите средства на новый кошелёк.",
                true,
            )
            BackupAction("Отозвать доступ", enabled, danger = true, onClick = model::revoke)
            Link("Отмена", done)
        }

        BackupPage.Help -> {
            BackupGroup("Сохранение и восстановление") {
                BackupRow(R.drawable.pp_wallet, "Копия кошельков", "Файл .ppwallet и отдельный пароль")
                BackupRow(R.drawable.pp_shield, "Доступ к профилю", "Одноразовый файл .ppprofile и seed-фраза")
                BackupRow(R.drawable.pp_vault, "Системный TRX", "Файл .pptrx и соответствующий кошелёк")
            }
            DeviceNote("Забыли пароль? Сбросить его нельзя. Используйте seed-фразу или создайте новую копию на устройстве с доступом.", true)
            BackupAction("Понятно", enabled, onClick = done)
        }

        BackupPage.Saved, BackupPage.Restored, BackupPage.Checked, BackupPage.Revoked -> {
            val message = when (state.page) {
                BackupPage.Restored -> "Кошельки добавлены. История синхронизируется."
                BackupPage.Checked -> if (state.file?.revoked == true) {
                    "Пароль верный, но доступ по этой копии отозван. Для входа выберите другую копию или создайте новую."
                } else {
                    "Пароль верный. Содержимое файла не повреждено."
                }
                BackupPage.Revoked -> "Этот файл больше не подтверждает вход в ProfPay."
                else -> "Зашифрованный файл записан и проверен."
            }
            BackupIntro(state.page.title, message)
            BackupAction("Готово", enabled, onClick = done)
        }
    }
}

@Composable
internal fun BackupHome(
    state: BackupState,
    create: () -> Unit,
    show: (BackupPage) -> Unit,
    refresh: () -> Unit,
) {
    val last = state.history?.backups?.firstOrNull { !it.revoked }

    if (last == null) {
        val title = if (state.history == null) "Копии кошельков" else "Создайте копию"
        BackupBanner(title, "Сохраните кошельки и Системный TRX в одном файле.", "Защита паролем")
    } else {
        val reserve = if (last.reserve) " · Системный TRX" else ""
        BackupBanner("Копия готова", "${date(last.createdAt)}\n${walletCount(last.count)}$reserve", "Зашифровано")
    }

    BackupAction("Создать копию", !state.busy, onClick = create)
    BackupGroup("Хранение") {
        val text = when {
            state.paused -> "Автокопирование приостановлено"
            state.autoEnabled -> "Автокопирование включено"
            else -> "Настроить автокопирование"
        }
        BackupRow(R.drawable.pp_drive, "Google Drive", text) { show(BackupPage.Drive) }
        BackupRow(R.drawable.pp_history, "История копий", "Проверка и отзыв доступа") {
            show(BackupPage.History)
        }
    }

    BackupGroup("Доступ") {
        BackupRow(R.drawable.pp_download, "Восстановить", "Из файла или Google Drive") {
            show(BackupPage.Restore)
        }
        BackupRow(R.drawable.pp_shield, "Входы по копии", "Устройства и время входа") {
            show(BackupPage.Log)
        }
    }

    if (state.error != null) {
        Link("Повторить загрузку", refresh)
    } else if (state.pendingSave) {
        Link("Обновить список", refresh)
    }
}

@Composable
internal fun BackupPassword(state: BackupState, confirm: (CharArray) -> Unit, link: () -> Unit) {
    val creating = state.page == BackupPage.Password
    val focus = LocalFocusManager.current

    // Пароли живут только на этом экране и не попадают в сохранённое состояние Android.
    val password = remember(state.page) { TextFieldState() }
    val repeated = remember(state.page) { TextFieldState() }

    DisposableEffect(password, repeated) {
        onDispose {
            password.clearText()
            repeated.clearText()
        }
    }

    fun submit() {
        val text = password.text
        if (state.busy || !text.isValidBackupPassword() || (creating && !text.contentEquals(repeated.text))) return

        val secret = CharArray(text.length) { text[it] }
        password.clearText()
        repeated.clearText()
        focus.clearFocus()

        confirm(secret)
    }

    if (creating) {
        CreateBackupPassword(state, password, repeated, onSave = ::submit, onEditSelection = link)
    } else if (state.page == BackupPage.Unlock) {
        UnlockBackupContent(state, password, onOpen = ::submit)
    } else {
        BackupIntro("Введите пароль", "Пароль, который вы задали при создании файла .ppwallet.")
        RecoveryPasswordField("Пароль копии", password, null)
        DeviceNote("ProfPay не сможет восстановить пароль. Сохраните его отдельно от файла.", true)

        BackupAction("Проверить", !state.busy && password.text.isValidBackupPassword(), onClick = ::submit)
        Link("Забыли пароль?", link)
    }
}

@Composable
private fun Link(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, textAlign = TextAlign.Center)
    }
}

private fun date(time: Long): String = time.deviceTimeLabel()

internal fun walletCount(count: Int): String = backupCount(count, "кошелёк", "кошелька", "кошельков")

internal fun addressCount(count: Int): String = backupCount(count, "адрес", "адреса", "адресов")

private fun backupCount(count: Int, one: String, few: String, many: String): String {
    val word = when {
        count % 100 in 11..14 -> many
        count % 10 == 1 -> one
        count % 10 in 2..4 -> few
        else -> many
    }

    return "$count $word"
}
