package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.common.WalletSpace
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.navigation.BackTitleBar
import com.profpay.data.config.repository.AutoAmlPreferences
import com.profpay.data.config.repository.AutoAmlSettingsRepositoryImpl
import com.profpay.data.config.repository.BiometricSettingsRepositoryImpl.Companion.BIOMETRIC_LOGIN
import com.profpay.data.config.repository.BiometricSettingsRepositoryImpl.Companion.BIOMETRY_HIDDEN
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.model.BackupLogin
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.domain.user.model.LoginAlert
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.model.ProfileProtectionStatus
import com.profpay.domain.user.repository.local.SettingsLocalRepository
import com.profpay.domain.wallet.model.BackupItem
import com.profpay.feature.auth.presentation.components.PinScreenLayout
import com.profpay.feature.settings.presentation.account.AccountScreen
import com.profpay.feature.settings.presentation.aml.AmlSettingsScreen
import com.profpay.feature.settings.presentation.aml.AutoAmlAvailability
import com.profpay.feature.settings.presentation.aml.SettingsAmlRoute
import com.profpay.feature.settings.presentation.backups.BackupHeader
import com.profpay.feature.settings.presentation.backups.WalletBackupScreen
import com.profpay.feature.settings.presentation.backups.components.compactBackupLayout
import com.profpay.feature.settings.presentation.backups.create.CreateBackupContent
import com.profpay.feature.settings.presentation.backups.drive.DriveBackupContent
import com.profpay.feature.settings.presentation.backups.history.BackupLogContent
import com.profpay.feature.settings.presentation.backups.home.BackupHome
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import com.profpay.feature.settings.presentation.backups.model.BackupScreenEvent
import com.profpay.feature.settings.presentation.backups.model.BackupState
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.backups.model.toUiState
import com.profpay.feature.settings.presentation.backups.password.BackupPassword
import com.profpay.feature.settings.presentation.main.SettingsScreen
import com.profpay.feature.settings.presentation.main.SettingsViewModel
import com.profpay.feature.settings.presentation.model.ProfileState
import com.profpay.feature.settings.presentation.model.SettingsProfile
import com.profpay.feature.settings.presentation.model.SettingsTheme
import com.profpay.feature.settings.presentation.notifications.NotificationsScreen
import com.profpay.feature.settings.presentation.security.components.SecurityFrame
import com.profpay.feature.settings.presentation.security.components.SecurityLayout
import com.profpay.feature.settings.presentation.security.devices.DevicesScreen
import com.profpay.feature.settings.presentation.security.devices.notices.LoginWarningContent
import com.profpay.feature.settings.presentation.security.devices.requests.DeviceRequestDialog
import com.profpay.feature.settings.presentation.security.devices.requests.DeviceRequestReview
import com.profpay.feature.settings.presentation.security.recovery.ProfileRecoveryFileDialog
import com.profpay.feature.settings.presentation.security.recovery.ProfileRecoveryFileScreen
import com.profpay.wallet.presentation.connection.ConnectionHost
import com.profpay.wallet.presentation.connection.LocalConnection
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.navigation.settingsFrame
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito.mock

class SettingsProfileTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val linked = SettingsProfile(10428, "a820cd1234567890578bd2", 482106357, "@alex_demo")
    private val preferences by lazy {
        // Ранее установленные версии уже записали настройки в этот файл.
        compose.activity.getSharedPreferences("T_WALLET_EXC_KEY", Context.MODE_PRIVATE)
    }
    private lateinit var saved: Map<String, Boolean?>
    private var autoAmlEnabledSince: Long? = null

    @Before
    fun setDefaults() {
        saved = listOf(AutoAmlPreferences.ENABLED_KEY, BIOMETRIC_LOGIN, BIOMETRY_HIDDEN).associateWith {
            if (preferences.contains(it)) preferences.getBoolean(it, false) else null
        }
        autoAmlEnabledSince = preferences.getLong("auto_aml_history_since", 0).takeIf { it > 0 }
        preferences.edit {
            saved.keys.forEach { remove(it) }
            remove("auto_aml_history_since")
        }
    }

    @After
    fun restoreSettings() {
        preferences.edit {
            saved.forEach { (key, value) ->
                if (value == null) remove(key) else putBoolean(key, value)
            }

            val since = autoAmlEnabledSince
            if (since == null) remove("auto_aml_history_since") else putLong("auto_aml_history_since", since)
        }
    }

    @Test
    fun backupLogGroupsPreviousEntriesAndOpensDetailsInBothThemes() {
        var dark by mutableStateOf(false)
        var refreshes = 0
        val state = backupLog()

        screen(dark = { dark }) {
            BackupLogPage(state, onRefresh = { refreshes++ })
        }

        val labels = listOf(
            "Google Pixel 9a", "Сегодня", "Samsung Galaxy S24", "Вчера", "Google Pixel 8", "Не узнаёте вход?",
        )

        fun bounds() = labels.map { label ->
            compose
                .onNodeWithText(label)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        }

        capture("backup-log-light")
        val light = bounds()
        assertTrue(light.zipWithNext().all { (first, next) -> first.bottom < next.top })

        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot
        val gap = with(compose.density) { 8.dp.toPx() }
        assertTrue(light.last().bottom + gap <= navigation.top)

        compose.onNodeWithText("08:16").assertIsDisplayed()
        compose.onNodeWithText("19:42").assertIsDisplayed()

        compose.onNodeWithText("Google Pixel 9a").performClick()
        compose.onNodeWithText("203.0.113.42").assertIsDisplayed()
        capture("backup-log-detail-light", dialog = true)
        compose.onNodeWithText("Понятно").performClick()

        compose.runOnIdle { dark = true }
        capture("backup-log-dark")
        assertEquals(light, bounds())
        compose.onNodeWithText("Обновить").performClick()
        assertEquals(1, refreshes)

        compose.onNodeWithText("Samsung Galaxy S24").performClick()
        compose.onNodeWithText("198.51.100.7").assertIsDisplayed()
        compose.onNodeWithText("09b75c6d").assertIsDisplayed()
        capture("backup-log-detail-dark", dialog = true)

        compose.onAllNodesWithText("Не узнаёте вход?").onLast().performClick()
        compose.onNodeWithText("Ключи внутри файла", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()
        compose.onNodeWithText("Последний вход").assertIsDisplayed()
    }

    @Test
    fun backupLogDistinguishesEmptyHistoryFromRefreshFailure() {
        var dark by mutableStateOf(false)
        var state by mutableStateOf(BackupState(page = BackupPage.Log, busy = true))
        var refreshes = 0
        var helpOpened = false

        screen(dark = { dark }) {
            BackupLogPage(state, onRefresh = { refreshes++ }, onHelp = { helpOpened = true })
        }

        compose.onNodeWithText("Загружаем журнал…").assertIsDisplayed()
        compose.runOnIdle { state = state.copy(busy = false, error = "Нет соединения") }
        compose.onNodeWithText("Входов пока нет").assertDoesNotExist()
        compose.onNodeWithText("Нет соединения").assertIsDisplayed()
        capture("backup-log-error")
        compose.onNodeWithText("Повторить").performClick()

        compose.runOnIdle { state = state.copy(error = null, history = BackupHistory(emptyList(), emptyList())) }
        capture("backup-log-empty-light")
        val title = compose.onNodeWithText("Входов пока нет").assertIsDisplayed()
        val bounds = title.fetchSemanticsNode().boundsInRoot

        compose.runOnIdle { dark = true }
        capture("backup-log-empty-dark")
        assertEquals(bounds, title.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("Как защитить копию").performClick()
        compose.onNodeWithText("Храните пароль отдельно", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()

        compose.onNodeWithContentDescription("Помощь").performClick()
        compose.onNodeWithText("Какие входы здесь видны?").assertIsDisplayed()
        compose.onNodeWithText("О резервных копиях").performClick()
        assertTrue(helpOpened)

        compose.onNodeWithText("Обновить").performClick()
        assertEquals(2, refreshes)
        compose.runOnIdle { state = state.copy(busy = true) }
        compose.onNodeWithText("Обновить").assertIsNotEnabled()

        compose.runOnIdle { state = state.copy(busy = false, error = "Нет соединения") }
        compose.onNodeWithText("Не удалось загрузить журнал").assertIsDisplayed()
        compose.runOnIdle { state = backupLog().copy(error = "Нет соединения") }
        compose.onNodeWithText("Показаны данные", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Google Pixel 9a").assertIsDisplayed()
    }

    @Test
    fun backupLogKeepsLongHistoryReachableWithLargeText() {
        val now = System.currentTimeMillis()
        val events = List(100) { index ->
            BackupLogin("a8f3c102", "Тестовое устройство $index", "2001:db8::1", now - index * 60_000L)
        }
        var state by mutableStateOf(BackupState(page = BackupPage.Log, history = BackupHistory(emptyList(), events)))

        screen {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 760.dp))) {
                val density = Density(LocalDensity.current.density, 1.4f)

                CompositionLocalProvider(LocalDensity provides density) {
                    BackupLogPage(state)
                }
            }
        }

        compose.onNodeWithText("Тестовое устройство 0").assertIsDisplayed()
        capture("backup-log-large")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Не узнаёте вход?"))
        tapAboveNavigation("Тестовое устройство 99")
        compose.onNodeWithText("2001:db8::1").assertIsDisplayed()
        compose.onNodeWithText("Понятно").performScrollTo().performClick()

        compose.runOnIdle {
            val unknown = BackupLogin("a8f3c102", at = now)
            state = state.copy(history = BackupHistory(emptyList(), listOf(unknown)))
        }
        compose.onNodeWithText("Других входов нет").assertIsDisplayed()
        compose.onNodeWithText("Устройство").performClick()
        compose.onNodeWithText("Нет данных").assertIsDisplayed()
    }

    private fun backupLog(): BackupState {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        fun time(day: LocalDate, hour: Int, minute: Int) = day
            .atTime(hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val logins = listOf(
            BackupLogin("a8f3c102", "Google Pixel 9a", "203.0.113.42", time(today, 10, 24)),
            BackupLogin("09b75c6d", "Samsung Galaxy S24", "198.51.100.7", time(today, 8, 16)),
            BackupLogin("a8f3c102", "Google Pixel 8", "192.0.2.86", time(today.minusDays(1), 19, 42)),
        )

        return BackupState(page = BackupPage.Log, history = BackupHistory(emptyList(), logins))
    }

    @Composable
    private fun BackupLogPage(state: BackupState, onRefresh: () -> Unit = {}, onHelp: () -> Unit = {}) {
        SecurityFrame(frame = settingsFrame(), header = { BackupHeader(state.toUiState(), settingsFrame(), onBack = {}, onHelp = onHelp) }) { _, _, inset ->
            BackupLogContent(
                state.toUiState(),
                onRefresh,
                bottomPadding = settingsFrame().bottomPadding,
                modifier = Modifier.padding(horizontal = inset),
            )
        }
    }

    @Test
    fun backupVersionsKeepFileIdentityAndOnlyActiveCopiesCanBeRevoked() {
        val active = BackupInfo("active-copy", "DRIVE", 2, true, 1_798_992_000_000L, false)
        val revoked = active.copy(id = "revoked-copy", storage = "FILE", revoked = true)
        var dark by mutableStateOf(false)
        val events = mutableListOf<BackupScreenEvent>()

        screen(dark = { dark }) {
            WalletBackupScreen(
                state = BackupUiState(page = BackupPage.History, history = BackupHistory(listOf(active, revoked), emptyList())),
                frame = settingsFrame(),
                onEvent = events::add,
                onPassword = { error("Запрос пароля не ожидался") },
                onSeed = {},
                onBack = {},
            )
        }

        click("Проверить файл · active-c")
        compose.runOnIdle { dark = true }
        click("Вход отозван · revoked-")
        compose.onAllNodesWithText("Отозвать доступ").assertCountEquals(1)
        click("Отозвать доступ")
        click("Входы по копии")

        compose.runOnIdle {
            assertEquals(
                listOf(
                    BackupScreenEvent.ChooseFile(false, active),
                    BackupScreenEvent.ChooseFile(false, revoked),
                    BackupScreenEvent.Show(BackupPage.Revoke, active),
                    BackupScreenEvent.Show(BackupPage.Log),
                ),
                events,
            )
        }
    }

    @Test
    fun backupRestoreRoutesFileDriveAndSeedInBothThemes() {
        var dark by mutableStateOf(false)
        var seedSelected = false
        val events = mutableListOf<BackupScreenEvent>()

        screen(dark = { dark }) {
            WalletBackupScreen(
                state = BackupUiState(page = BackupPage.Restore),
                frame = settingsFrame(),
                onEvent = events::add,
                onPassword = { error("Запрос пароля не ожидался") },
                onSeed = { seedSelected = true },
                onBack = {},
            )
        }

        click("Выбрать файл")
        compose.runOnIdle { dark = true }
        click("Google Drive")
        click("Ввести seed-фразу")

        compose.runOnIdle {
            assertEquals(
                listOf(BackupScreenEvent.ChooseFile(false), BackupScreenEvent.ChooseFile(true)),
                events,
            )
            assertTrue(seedSelected)
        }
    }

    @Test
    fun newBackupSelectionAndDestinationWorkInBothThemes() {
        var dark by mutableStateOf(false)
        var state by mutableStateOf(newBackup())
        var submitted: BackupState? = null

        screen(dark = { dark }) {
            NewBackupPage(state, update = { state = it }, onContinue = { submitted = state })
        }

        val labels = listOf("2 кошелька", "Wallet 1", "Wallet 2", "Системный TRX", "Файл", "Google Drive", "Продолжить")

        fun bounds() = labels.map { label ->
            compose
                .onNodeWithText(label)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        }

        capture("new-copy-light")
        val light = bounds()

        compose.runOnIdle { dark = true }
        capture("new-copy-dark")
        assertEquals(light, bounds())

        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot
        assertTrue(light.last().bottom < navigation.top)

        compose.onNodeWithText("14 адресов · Системный TRX").assertIsDisplayed()
        compose.onNodeWithText("Wallet 1").assertIsOn().performClick()
        compose.onNodeWithText("1 кошелёк").assertIsDisplayed()
        compose.onNodeWithText("7 адресов · Системный TRX").assertIsDisplayed()
        compose.onNodeWithText("Системный TRX").assertIsOn().performClick()
        compose.onNodeWithText("7 адресов").assertIsDisplayed()

        click("Выбрать всё")
        compose.onNodeWithText("Wallet 1").assertIsOn()
        compose.onNodeWithText("Системный TRX").assertIsOn()
        click("Снять выбор")
        compose.onNodeWithText("Wallet 2").assertIsOff()
        compose.onNodeWithText("Системный TRX").assertIsOff().performClick()
        compose.onNodeWithText("Нет кошельков").assertIsDisplayed()
        compose.onNodeWithText("Выберите кошелёк").assertIsNotEnabled()
        capture("new-copy-empty")

        click("Wallet 2")
        compose.onNodeWithText("Файл").assertIsSelected()
        click("Google Drive")
        compose.onNodeWithText("Google Drive").assertIsSelected()
        tapAboveNavigation("Продолжить")
        assertEquals(newBackup().toggle("TDemo1WalletAbcd").copy(drive = true), submitted)

        click("Файл")
        compose.onNodeWithText("Файл").assertIsSelected()
        compose.runOnIdle { state = state.copy(busy = true) }
        for (label in listOf("Выбрать всё", "Wallet 1", "Системный TRX", "Google Drive", "Продолжить")) {
            compose.onNodeWithText(label).assertIsNotEnabled()
        }
    }

    @Test
    fun automaticBackupKeepsDriveAndExplainsProtectionWithoutReserve() {
        var state by mutableStateOf(newBackup().copy(automatic = true, drive = true, reserve = null, includeReserve = false))

        screen { NewBackupPage(state, update = { state = it }) }

        capture("new-copy-auto")
        compose.onNodeWithText("14 адресов").assertIsDisplayed()
        compose.onNodeWithText("Системный TRX").assertDoesNotExist()
        compose.onNodeWithText("Файл").assertDoesNotExist()
        compose.onNodeWithText("Автокопирование").assertIsDisplayed()
        compose.onNodeWithText("три файла на Диске", substring = true).assertIsDisplayed()

        click("Снять выбор")
        click("Выбрать всё")
        compose.runOnIdle {
            assertTrue(state.automatic && state.drive && !state.includeReserve)
            assertEquals(2, state.selected.size)
        }

        compose.onNodeWithContentDescription("Помощь").performClick()
        compose.onNodeWithText("Что войдёт в копию").assertIsDisplayed()
        compose.onNodeWithText("Отдельный ключ", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Понятно").performClick()

        compose.onNodeWithText("Храните пароль отдельно", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Как защитить копию").assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()
        compose.onNodeWithText("Продолжить").assertIsEnabled()
    }

    @Test
    fun newBackupFitsNarrowScreensAndScrollsWithLargeText() {
        var fontScale by mutableStateOf(1f)
        var state by mutableStateOf(newBackup())
        var continued = false

        screen {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 760.dp))) {
                val density = Density(LocalDensity.current.density, fontScale)

                CompositionLocalProvider(LocalDensity provides density) {
                    NewBackupPage(state, update = { state = it }, onContinue = { continued = true })
                }
            }
        }

        capture("new-copy-narrow")
        val file = compose.onNodeWithText("Файл")
        val drive = compose.onNodeWithText("Google Drive")
        assertTrue(file.fetchSemanticsNode().boundsInRoot.right < drive.fetchSemanticsNode().boundsInRoot.left)

        compose.runOnIdle { fontScale = 1.4f }
        drive.performScrollTo()
        capture("new-copy-large")
        assertTrue(file.fetchSemanticsNode().boundsInRoot.bottom < drive.fetchSemanticsNode().boundsInRoot.top)

        compose.runOnIdle {
            val extra = (3..9).map { BackupItem("TDemoWallet$it", "Кошелёк с длинным названием $it", 1) }
            state = state.copy(items = state.items + extra).selectAll(true)
        }
        compose.onNodeWithText("21 адрес · Системный TRX").performScrollTo().assertIsDisplayed()
        tapAboveNavigation("Кошелёк с длинным названием 9")
        compose.onNodeWithText("Кошелёк с длинным названием 9").assertIsOff()
        compose.runOnIdle { assertEquals(20, state.toUiState().selectedAddressCount) }

        compose.onNodeWithText("20 адресов · Системный TRX").performScrollTo().assertIsDisplayed()
        tapAboveNavigation("Продолжить")
        assertTrue(continued)
    }

    private fun newBackup(): BackupState {
        val items = listOf(
            BackupItem("TDemo1WalletAbcd", "Wallet 1", 7),
            BackupItem("TDemo2WalletEfgh", "Wallet 2", 7),
        )

        return BackupState(page = BackupPage.Create, items = items, reserve = "TDemoReserve").selectAll(true)
    }

    @Composable
    private fun NewBackupPage(state: BackupState, update: (BackupState) -> Unit, onContinue: () -> Unit = {}) {
        SecurityLayout(
            frame = settingsFrame(),
            header = { BackupHeader(state.toUiState(), settingsFrame(), onBack = {}, onHelp = {}) },
        ) { _, _ ->
            CreateBackupContent(
                state = state.toUiState(),
                onToggle = { update(state.toggle(it)) },
                onToggleAll = { update(state.selectAll(!state.allSelected)) },
                onDestination = { update(state.copy(drive = it)) },
                onContinue = onContinue,
            )
        }
    }

    @Test
    fun driveActionsAndHelpKeepTheirPositionsInBothThemes() {
        var dark by mutableStateOf(false)
        var state by mutableStateOf(BackupState(page = BackupPage.Drive))
        val actions = mutableListOf<String>()

        screen(dark = { dark }) {
            DrivePage(state) { actions.add(it) }
        }

        fun bounds() = listOf("Сохранить", "Восстановить", "Настроить", "История версий").map { label ->
            compose
                .onNodeWithText(label)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        }

        capture("drive-duet-light")
        val light = bounds()
        val (save, restore, setup, history) = light
        assertTrue(save.right < restore.left)
        assertEquals(save.top, restore.top)
        assertEquals(save.bottom, restore.bottom)
        assertTrue(restore.bottom < setup.top && setup.bottom <= history.top)

        val notice = compose.onNodeWithText("зашифрованные копии останутся", substring = true)
        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot
        assertTrue(notice.fetchSemanticsNode().boundsInRoot.bottom < navigation.top)
        compose.onNodeWithText("Не настроено").assertIsDisplayed()

        compose.runOnIdle { dark = true }
        capture("drive-duet-dark")
        assertEquals(light, bounds())

        compose.onNodeWithContentDescription("Помощь").performClick()
        click("Сохранить")
        click("Восстановить")
        click("Настроить")
        click("История версий")
        assertEquals(listOf("help", "save", "restore", "configure", "history"), actions)

        notice.performClick()
        compose.onNodeWithText("Защита копий").assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()

        compose.runOnIdle { state = state.copy(busy = true) }
        for (label in listOf("Сохранить", "Восстановить", "Настроить", "История версий")) {
            compose.onNodeWithText(label).assertIsNotEnabled()
        }
    }

    @Test
    fun driveAutoBackupOnlyDisablesAfterExplicitAction() {
        var state by mutableStateOf(BackupState(page = BackupPage.Drive, autoEnabled = true))
        val actions = mutableListOf<String>()

        screen { DrivePage(state) { actions.add(it) } }

        compose.onNodeWithText("Включено").assertIsDisplayed()
        click("Управлять")
        compose.onNodeWithText("Отключить автокопирование").assertIsDisplayed()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }

        compose.runOnIdle { state = state.copy(paused = true) }
        compose.onNodeWithText("На паузе").assertIsDisplayed()
        capture("drive-duet-paused")
        click("Проверить настройки")
        compose.onNodeWithText("Проверьте подключение", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Отключить автокопирование").performClick()
        compose.runOnIdle { assertEquals(listOf("disable"), actions) }

        compose.runOnIdle { state = state.copy(autoEnabled = false, paused = false) }
        compose.onNodeWithText("Настроить").assertIsDisplayed()
        compose.onNodeWithText("На паузе").assertDoesNotExist()
    }

    @Test
    fun driveCardsFitNarrowScreensAndStackForLargeText() {
        var fontScale by mutableStateOf(1f)
        val actions = mutableListOf<String>()

        screen {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 760.dp))) {
                val density = Density(LocalDensity.current.density, fontScale)

                CompositionLocalProvider(LocalDensity provides density) {
                    DrivePage(BackupState(page = BackupPage.Drive)) { actions.add(it) }
                }
            }
        }

        val save = compose.onNodeWithText("Сохранить")
        val restore = compose.onNodeWithText("Восстановить")
        assertTrue(save.fetchSemanticsNode().boundsInRoot.right < restore.fetchSemanticsNode().boundsInRoot.left)
        capture("drive-duet-narrow")

        val captions = mapOf(
            "Сохранить" to 1,
            "Восстановить" to 1,
            "Выбрать кошельки\nи задать пароль" to 2,
            "Открыть файл\n.ppwallet с Диска" to 2,
        )

        for ((label, lines) in captions) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose
                .onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

            assertEquals(label, lines, layouts.single().lineCount)
            assertTrue(label, !layouts.single().hasVisualOverflow)
        }

        compose.runOnIdle { fontScale = 1.3f }
        assertTrue(save.fetchSemanticsNode().boundsInRoot.bottom < restore.fetchSemanticsNode().boundsInRoot.top)
        capture("drive-duet-large-text")

        click("Сохранить")
        click("Восстановить")
        click("Настроить")
        tapAboveNavigation("История версий")
        assertEquals(listOf("save", "restore", "configure", "history"), actions)
    }

    @Composable
    private fun DrivePage(state: BackupState, action: (String) -> Unit) {
        SecurityLayout(
            frame = settingsFrame(),
            header = { BackupHeader(state.toUiState(), settingsFrame(), onBack = {}, onHelp = { action("help") }) },
        ) { _, _ ->
            DriveBackupContent(
                state = state.toUiState(),
                onSave = { action("save") },
                onRestore = { action("restore") },
                onConfigure = { action("configure") },
                onDisable = { action("disable") },
                onHistory = { action("history") },
            )
        }
    }

    @Test
    fun walletBackupActionsAndPasswordWorkInBothThemes() {
        var dark by mutableStateOf(false)
        var page by mutableStateOf(BackupPage.Home)
        val file = BackupInfo(UUID.randomUUID().toString(), "DRIVE", 2, true, System.currentTimeMillis(), false)
        val state = BackupState(history = BackupHistory(listOf(file), emptyList()))

        screen(dark = { dark }) {
            SecurityLayout(
                frame = settingsFrame(),
                header = {
                    BackTitleBar(
                        title = stringResource(page.title),
                        onBack = {},
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        hasConnectionIssue = LocalConnection.current.issue != null,
                        connectionIndicator = { ConnectionCapsule(it, compact = true) },
                    )
                },
                sectionSpacing = if (compactBackupLayout) 8.dp else 12.dp,
            ) { _, _ ->
                if (page == BackupPage.Home) {
                    BackupHome(state.toUiState(), { page = BackupPage.Password }, { page = it }, {})
                } else {
                    BackupPassword(state.copy(page = page).toUiState(), { it.fill('\u0000') }, {})
                }
            }
        }

        compose.onNodeWithText("Копия готова").assertIsDisplayed()
        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot
        val lastItem = compose.onNodeWithText("Входы по копии").fetchSemanticsNode().boundsInRoot
        assertTrue(lastItem.bottom < navigation.top)
        capture("wallet-backup-light")
        compose.runOnIdle { dark = true }
        compose.onNodeWithText("Google Drive").assertIsDisplayed()
        capture("wallet-backup-dark")

        compose.onNodeWithText("Создать копию").performClick()
        compose.onNodeWithText("Зашифровать и сохранить").performScrollTo().assertIsNotEnabled()
        capture("wallet-password-dark")
        compose.runOnIdle { dark = false }
        capture("wallet-password-light")
    }

    @Test
    fun backupPasswordValidatesConfirmationAndClearsBothFieldsAfterSaving() {
        var dark by mutableStateOf(false)
        var state by mutableStateOf(BackupState(page = BackupPage.Password))
        var submissions = 0
        val password = UUID.randomUUID().toString().take(15)

        screen(dark = { dark }) {
            PasswordPage(state, confirm = { secret ->
                try {
                    assertTrue(secret.contentEquals(password.toCharArray()))
                    submissions++
                } finally {
                    secret.fill('\u0000')
                }
            })
        }

        val first = compose.onNodeWithText("Новый пароль")
        val repeat = compose.onNodeWithText("Повторите пароль")
        val save = compose.onNodeWithText("Зашифровать и сохранить")
        val change = compose.onNodeWithText("Изменить состав")
        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot

        fun bounds() = listOf(first, repeat, save, change).map { item ->
            item.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }

        compose.onNodeWithText("0 / 128").assertIsDisplayed()
        save.assertIsNotEnabled()
        capture("copy-password-empty-light")
        val empty = bounds()

        compose.runOnIdle { dark = true }
        capture("copy-password-empty-dark")
        assertEquals(empty, bounds())
        first.performTextInput(password.take(10))
        compose.onNodeWithText("10 / 128").assertIsDisplayed()
        capture("copy-password-typing")

        first.performTextReplacement(password)
        first.performImeAction()
        repeat.assertIsFocused()
        repeat.performTextInput(password.dropLast(1))
        compose.onNodeWithText("Пароли не совпадают").assertExists()
        save.assertIsNotEnabled()
        repeat.performImeAction()
        capture("copy-password-mismatch")

        repeat.performTextReplacement(password)
        repeat.performImeAction()
        compose.onNodeWithText("Пароли совпадают").assertIsDisplayed()
        compose.onNodeWithText("Пароли не совпадают").assertDoesNotExist()
        save.assertIsEnabled()
        capture("copy-password-ready-dark")
        val ready = bounds()
        assertTrue(ready.last().bottom < navigation.top)

        compose.runOnIdle { dark = false }
        capture("copy-password-ready-light")
        assertEquals(ready, bounds())

        compose.onAllNodesWithContentDescription("Показать пароль").onFirst().performClick()
        compose.onNodeWithContentDescription("Скрыть пароль").performClick()
        compose.runOnIdle { state = state.copy(busy = true) }
        save.assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(busy = false) }

        save.assertIsEnabled().performClick()
        compose.onNodeWithText("0 / 128").assertIsDisplayed()
        compose.onNodeWithText("Пароли совпадают").assertDoesNotExist()
        compose.onNodeWithText("Пароли не совпадают").assertDoesNotExist()
        save.assertIsNotEnabled()
        assertEquals(1, submissions)
    }

    @Test
    fun backupPasswordKeepsLimitsHelpAndSelectionOnNarrowScreens() {
        val state = BackupState(page = BackupPage.Password, drive = true, automatic = true)
        var editing by mutableStateOf(true)
        var help = false

        screen {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 760.dp))) {
                val density = Density(LocalDensity.current.density, 1.4f)

                CompositionLocalProvider(LocalDensity provides density) {
                    if (editing) PasswordPage(state, onHelp = { help = true }, onLink = { editing = false })
                }
            }
        }

        compose.onNodeWithText("копию с Google Диска", substring = true).assertIsDisplayed()
        capture("copy-password-large")
        compose.onNodeWithContentDescription("Помощь").performClick()
        compose.onNodeWithText("Как выбрать пароль?").assertIsDisplayed()
        click("О резервных копиях")
        assertTrue(help)

        val password = UUID.randomUUID().toString().repeat(4)
        val first = compose.onNodeWithText("Новый пароль")
        val repeat = compose.onNodeWithText("Повторите пароль")
        val save = compose.onNodeWithText("Зашифровать и сохранить")
        first.performTextInput(password.take(14))
        repeat.performTextInput(password.take(14))
        save.assertIsNotEnabled()

        first.performTextReplacement(" ".repeat(15))
        repeat.performTextReplacement(" ".repeat(15))
        compose.onNodeWithText("Пароль не может состоять из пробелов").assertExists()
        save.assertIsNotEnabled()

        first.performTextReplacement(password)
        repeat.performTextReplacement(password.take(128))
        repeat.performImeAction()
        compose.onNodeWithText("128 / 128").assertExists()
        save.assertIsEnabled()
        tapAboveNavigation("Изменить состав")
        first.assertDoesNotExist()

        compose.runOnIdle { editing = true }
        compose.onNodeWithText("0 / 128").assertExists()
        save.assertIsNotEnabled()
    }

    @Test
    fun unlockBackupKeepsPasswordMaskedAcrossSheetsAndThemes() {
        var dark by mutableStateOf(false)
        val password = UUID.randomUUID().toString().take(17)
        var submissions = 0

        screen(dark = { dark }) {
            PasswordPage(
                state = BackupState(page = BackupPage.Unlock),
                confirm = { secret ->
                    try {
                        assertTrue(secret.contentEquals(password.toCharArray()))
                        submissions++
                    } finally {
                        secret.fill('\u0000')
                    }
                },
                onHelp = { error("Подсказка не должна менять страницу") },
                onLink = { error("Восстановление должно оставаться на экране ввода") },
            )
        }

        val field = compose.onNodeWithText("Пароль копии")
        val open = compose.onNode(hasText("Открыть копию") and hasClickAction())
        val forgot = compose.onNodeWithText("Забыли пароль?")
        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot

        fun bounds() = listOf(field, open, forgot).map { node ->
            node.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }

        open.assertIsNotEnabled()
        capture("unlock-empty")
        field.performTextInput(password)
        field.performImeAction()
        open.assertIsEnabled()
        val light = bounds()
        assertTrue(light.last().bottom < navigation.top)
        capture("unlock-light")

        compose.runOnIdle { dark = true }
        assertEquals(light, bounds())
        capture("unlock-dark")

        for (night in listOf(false, true)) {
            val theme = if (night) "dark" else "light"
            compose.runOnIdle { dark = night }

            compose.onNodeWithContentDescription("Показать пароль").performClick()
            compose.onNodeWithContentDescription("Скрыть пароль").assertExists()
            compose.onNodeWithContentDescription("Помощь").performClick()
            compose.onNodeWithText("Какой пароль нужен?").assertIsDisplayed()
            compose.onNodeWithText("Проверьте файл").assertIsDisplayed()
            compose.onNodeWithText("Выберите кошельки").assertIsDisplayed()
            capture("unlock-help-$theme", dialog = true)
            click("Понятно")
            compose.onNodeWithText("Какой пароль нужен?").assertDoesNotExist()
            compose.onNodeWithContentDescription("Показать пароль").assertIsEnabled()

            forgot.performClick()
            compose.onNodeWithText("Есть доступ на другом устройстве").assertIsDisplayed()
            compose.onNodeWithText("Есть seed-фраза").assertIsDisplayed()
            capture("unlock-forgot-$theme", dialog = true)
            click("Понятно")
            compose.onNodeWithText("Есть seed-фраза").assertDoesNotExist()
            open.assertIsEnabled()
        }

        open.performClick()
        open.assertIsNotEnabled()
        assertEquals(1, submissions)
    }

    @Test
    fun unlockBackupHandlesShortInputBusyAndRetryOnNarrowScreens() {
        var state by mutableStateOf(BackupState(page = BackupPage.Unlock, drive = true))
        var attempts = 0
        val password = UUID.randomUUID().toString()

        screen {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 760.dp))) {
                val density = Density(LocalDensity.current.density, 1.4f)

                CompositionLocalProvider(LocalDensity provides density) {
                    PasswordPage(state, confirm = { secret ->
                        secret.fill('\u0000')
                        attempts++
                        state = state.copy(busy = true, error = null)
                    })
                }
            }
        }

        val field = compose.onNodeWithText("Пароль копии")
        val open = compose.onNode(hasText("Открыть копию") and hasClickAction())
        compose.onNodeWithText("копию на Google Диске", substring = true).assertExists()
        field.performTextInput(" ".repeat(15))
        compose.onNodeWithText("Пароль не может состоять из пробелов").assertExists()
        open.assertIsNotEnabled()

        field.performTextReplacement(password.take(14))
        compose.onNodeWithText("14 / 128").assertExists()
        open.assertIsNotEnabled()
        field.performTextReplacement(password.take(15))
        field.performImeAction()
        open.performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithText("Открываем копию…").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Помощь").assertIsNotEnabled()
        compose.onNodeWithText("Забыли пароль?").assertIsNotEnabled()
        field.assertIsNotEnabled()
        assertEquals(1, attempts)

        val problem = "Пароль не подошёл или файл повреждён. Проверьте пароль и попробуйте ещё раз."
        compose.runOnIdle { state = state.copy(busy = false, error = problem) }
        compose.onNodeWithText(problem).performScrollTo().assertIsDisplayed()
        open.assertIsNotEnabled()
        capture("unlock-error-large")

        field.performTextInput(password)
        field.performImeAction()
        compose.onNodeWithText(problem).assertDoesNotExist()
        open.performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(2, attempts) }
    }

    @Test
    fun openingAndVerifyingWalletFilesStillRequireOnlyOnePassword() {
        var page by mutableStateOf(BackupPage.Unlock)
        val password = UUID.randomUUID().toString()
        var submissions = 0
        var help = false

        screen {
            PasswordPage(
                state = BackupState(page = page),
                confirm = {
                    submissions++
                    it.fill('\u0000')
                },
                onLink = { help = true },
            )
        }

        for (action in listOf("Открыть копию", "Проверить")) {
            if (action == "Проверить") compose.runOnIdle { page = BackupPage.Verify }

            compose.onNodeWithText("Повторите пароль").assertDoesNotExist()
            val submit = compose.onNode(hasText(action) and hasClickAction())
            submit.assertIsNotEnabled()

            val field = compose.onNodeWithText("Пароль копии")
            field.performTextInput(password)
            field.performImeAction()
            submit.assertIsEnabled().performScrollTo().performClick()
            submit.assertIsNotEnabled()
        }

        assertEquals(2, submissions)
        click("Забыли пароль?")
        assertTrue(help)
    }

    @Composable
    private fun PasswordPage(
        state: BackupState,
        confirm: (CharArray) -> Unit = { it.fill('\u0000') },
        onHelp: () -> Unit = {},
        onLink: () -> Unit = {},
    ) {
        SecurityLayout(
            frame = settingsFrame(),
            header = { BackupHeader(state.toUiState(), settingsFrame(), onBack = {}, onHelp = onHelp) },
            sectionSpacing = if (compactBackupLayout) 8.dp else 12.dp,
        ) { _, _ ->
            BackupPassword(state.toUiState(), confirm, onLink)
        }
    }

    @Test
    fun devicesShowUnreadLoginInBothThemesEvenWithoutSystemNotifications() {
        val alert = LoginAlert(
            "event", "Другой телефон", 1000, "test-wallet-address",
            deviceId = 2, ip = "203.0.113.87", country = "Нидерланды", city = "Амстердам",
        )
        val status = DeviceStatus(
            wallet = alert.wallet,
            devices = listOf(
                LinkedDevice("Google Pixel 9a", true, 1000, 2000, id = 1),
                LinkedDevice(
                    "Samsung Galaxy S24", false, 1000, 3000, id = 2,
                    ip = "203.0.113.87", country = "Нидерланды", city = "Амстердам",
                ),
            ),
            alerts = listOf(alert),
        )
        var dark by mutableStateOf(false)
        var read: String? = null
        var openedReserve = false

        screen(dark = { dark }) {
            DevicesContent(
                status = status,
                securityEnabled = false,
                onBack = {},
                refresh = { read = it },
                openSettings = {},
                openReserve = { openedReserve = true },
            )
        }

        compose.onNodeWithText("Другой телефон").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { dark = true }
        compose
            .onAllNodesWithText("203.0.113.87")
            .onFirst()
            .performScrollTo()
            .assertIsDisplayed()
        click("Проверить вход")
        click("Это мой вход")
        compose.runOnIdle { assertEquals(alert.id, read) }
        compose.onNodeWithText("Этот телефон").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Мои устройства").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Выключены в Android").performScrollTo().assertIsDisplayed()
        tapAboveNavigation("Системный TRX")
        capture("devices-access-scrolled")
        compose.runOnIdle { assertTrue(openedReserve) }
    }

    @Test
    fun prismShowsOtherDevicesAndExplainsUnknownLoginsInBothThemes() {
        val firstLogin = 1_795_554_900_000L
        val latestLogin = 1_797_696_000_000L
        val alert = LoginAlert(
            "new-phone", "Samsung Galaxy S24", latestLogin, "TQ7fJi…V6NwK",
            deviceId = 2, ip = "203.0.113.87", country = "Нидерланды", city = "Амстердам",
        )
        val status = DeviceStatus(
            alert.wallet,
            listOf(
                LinkedDevice(
                    "Google Pixel 9a", true, firstLogin, latestLogin, id = 1,
                    ip = "192.0.2.14", country = "Россия", city = "Москва", loginAt = latestLogin,
                ),
                LinkedDevice(
                    "Samsung Galaxy S24", false, latestLogin, latestLogin, id = 2,
                    ip = alert.ip, country = alert.country, city = alert.city,
                ),
                LinkedDevice("Redmi Note 13", false, firstLogin, firstLogin, id = 3),
            ),
            listOf(alert),
        )
        var dark by mutableStateOf(false)
        var refreshFailed by mutableStateOf(false)

        screen(dark = { dark }) {
            DevicesContent(status, false, {}, {}, {}, {}, error = refreshFailed)
        }

        compose.onNodeWithText("Google Pixel 9a").performScrollTo().assertIsDisplayed()
        capture("devices-prism-light")

        compose.runOnIdle { dark = true }
        capture("devices-prism-dark")

        compose.runOnIdle { dark = false }
        click("Проверить вход")
        click("Не узнаю")
        compose.onNodeWithText("Не узнаёте устройство?").assertIsDisplayed()
        click("Понятно")

        compose.runOnIdle {
            dark = true
            refreshFailed = true
        }
        compose
            .onAllNodesWithText("203.0.113.87")
            .onFirst()
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Амстердам, Нидерланды", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Redmi Note 13").performScrollTo().assertIsDisplayed()
        capture("devices-prism-dark-error")
        tapAboveNavigation("Redmi Note 13")
        compose.onNodeWithText("Пока нет данных").assertIsDisplayed()
        click("Понятно")
    }

    @Test
    fun profileOpensAllSectionsAndSelectsThemes() {
        var theme by mutableStateOf(SettingsTheme.LIGHT)
        val opened = mutableListOf<String>()

        screen(dark = { theme == SettingsTheme.DARK }) {
            SettingsScreen(
                currentTheme = theme,
                onThemeSelected = { theme = it },
                onAccount = { opened.add("profile") },
                onAml = { opened.add("aml") },
                onNotifications = { opened.add("notifications") },
                onSecurity = { opened.add("security") },
                profileState = ProfileState.Ready(linked),
                appNotifications = true,
                telegramNotifications = true,
                autoAml = true,
                biometric = true,
                frame = settingsFrame(),
            )
        }

        compose.onNodeWithText("UNID 10428").assertIsDisplayed()
        capture("settings-light")
        click("@alex_demo")
        click("Безопасность")
        click("Проверка AML")
        click("Уведомления")
        compose.runOnIdle { assertEquals(listOf("profile", "security", "aml", "notifications"), opened) }

        click("Тема")
        compose.onNodeWithContentDescription("Выбрано").assertIsSelected()
        capture("theme", dialog = true)
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle { assertEquals(SettingsTheme.LIGHT, theme) }

        click("Тема")
        compose.onNodeWithText("Тёмная").performClick()
        compose.runOnIdle { assertEquals(SettingsTheme.DARK, theme) }
        compose.onNodeWithText("UNID 10428").performScrollTo()
        capture("settings-dark")
        compose.onNodeWithText("Политика конфиденциальности").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun pendingProfileDeviceCanBeApprovedInEitherTheme() {
        val time = 1_797_696_000_000L
        val request = PendingProfileDevice("test-id", "Galaxy S24", "203.0.113.42", "Россия", "Казань", time)
        val current = LinkedDevice("Google Pixel 9a", true, time, time, ip = "192.0.2.18", city = "Москва")
        val tablet = LinkedDevice("Galaxy Tab S9", false, time, time, ip = "192.0.2.24", city = "Москва")
        val status = DeviceStatus(
            "TQ7f9M…u3xP8",
            listOf(current, tablet),
            emptyList(),
            ProfileProtectionStatus(true, true),
            listOf(request),
        )
        var dark by mutableStateOf(false)
        val decisions = mutableListOf<Pair<String, Boolean>>()

        screen(dark = { dark }) {
            DevicesContent(
                status, true, {}, {}, {}, {},
                saveRecoveryFile = {},
                decideDevice = { pending, allowed -> decisions.add(pending.id to allowed) },
            )
        }

        fun positions() = listOf("Проверить вход", "Google Pixel 9a", "Galaxy Tab S9", "Резервный файл")
            .map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }

        compose.onNodeWithText("203.0.113.42").assertIsDisplayed()
        compose.onNodeWithText("Разрешить").assertDoesNotExist()
        capture("devices-access-light")
        val light = positions()

        click("Проверить вход")
        compose.onNodeWithText("Разрешить вход?").assertIsDisplayed()
        capture("devices-request-light", dialog = true)
        val slider = compose.onNodeWithContentDescription("Разрешить вход").performScrollTo()
        slider.performTouchInput {
            swipe(Offset(centerY, centerY), center)
            swipe(center, centerRight)
        }
        compose.runOnIdle { assertTrue(decisions.isEmpty()) }

        slider.performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }
        compose.runOnIdle { dark = true }
        capture("devices-access-dark")
        assertEquals(light, positions())

        click("Проверить вход")
        capture("devices-request-dark", dialog = true)
        click("Отклонить запрос")
        compose.runOnIdle { assertEquals(listOf(request.id to true, request.id to false), decisions) }
    }

    @Test
    fun closedRequestLeavesTheCompletedLoginUnreadAndReviewOpensTheRightDevice() {
        val now = System.currentTimeMillis()
        val request = PendingProfileDevice("one", "Samsung Galaxy S24", "203.0.113.42", "Россия", "Казань", now)
        val alert = LoginAlert("one", "Google Pixel 9a", now, "wallet-address", ip = "192.0.2.18", city = "Москва", country = "Россия")
        val status = DeviceStatus(alert.wallet, emptyList(), listOf(alert), pendingDevices = listOf(request))
        var dark by mutableStateOf(false)
        var busy by mutableStateOf(false)
        var opened = false
        val read = mutableListOf<String>()

        screen(dark = { dark }) {
            LoginWarningContent(status, busy, { opened = true }, { _, _ -> error("Unexpected decision") }, read::add)
        }

        compose.onNodeWithText("Ожидает разрешения").assertIsDisplayed()
        compose.onNodeWithText("Вход выполнен").assertDoesNotExist()
        capture("route-light", dialog = true)
        compose.runOnIdle { dark = true }
        capture("route-dark", dialog = true)
        compose.onNodeWithContentDescription("Закрыть").performClick()

        compose.onNodeWithText("Вход выполнен").assertIsDisplayed()
        val title = compose.onNodeWithText("Google Pixel 9a")
        val bounds = title.fetchSemanticsNode().boundsInRoot
        capture("capsule-dark")
        compose.runOnIdle { dark = false }
        assertEquals(bounds, title.fetchSemanticsNode().boundsInRoot)
        capture("capsule-light")

        click("Проверить вход")
        compose.onNodeWithText("192.0.2.18").assertExists()
        capture("capsule-details", dialog = true)
        click("Не узнаю")
        compose.onNodeWithText("Не узнаёте устройство?").assertIsDisplayed()
        click("Понятно")
        compose.runOnIdle { assertTrue(read.isEmpty()) }

        click("Проверить вход")
        click("Все устройства")
        compose.runOnIdle {
            assertTrue(opened)
            busy = true
        }
        compose.onNodeWithText("Это мой вход").assertIsNotEnabled()
        compose.runOnIdle { busy = false }
        click("Это мой вход")
        compose.runOnIdle { assertEquals(listOf(alert.id), read) }
    }

    @Test
    fun closingCapsuleNeverAcknowledgesAndDoesNotHideTheNextLogin() {
        val first = LoginAlert("a", null, 1000, "wallet-address")
        val second = first.copy(id = "b", model = "Другой телефон")
        var alerts by mutableStateOf(listOf(first))

        screen {
            LoginWarningContent(
                status = DeviceStatus(first.wallet, emptyList(), alerts),
                busy = false,
                openDevices = {},
                decideDevice = { _, _ -> error("Unexpected decision") },
                acknowledge = { error("Unexpected acknowledgement") },
            )
        }

        compose.onNodeWithText("Устройство Android").assertIsDisplayed()
        compose.onNodeWithContentDescription("Закрыть уведомление").performClick()
        compose.onNodeWithText("Вход выполнен").assertDoesNotExist()

        compose.runOnIdle { alerts = listOf(first, second) }
        compose.onNodeWithText("Другой телефон").assertIsDisplayed()
        click("Проверить вход")
        compose.onNodeWithText("Нет данных").assertExists()
    }

    @Test
    fun loginAccessibilityActionNeedsExplicitApprovalAndDropsChangedRequests() {
        var request by mutableStateOf(PendingProfileDevice("one", createdAt = 1000))
        var busy by mutableStateOf(true)
        val decisions = mutableListOf<Pair<String, Boolean>>()

        screen {
            LoginWarningContent(
                status = DeviceStatus("wallet", emptyList(), emptyList(), pendingDevices = listOf(request)),
                busy = busy,
                openDevices = {},
                decideDevice = { pending, approve -> decisions.add(pending.id to approve) },
                acknowledge = { error("Unexpected acknowledgement") },
            )
        }

        val slider = compose.onNodeWithContentDescription("Разрешить вход")
        slider.assertIsNotEnabled()
        compose.runOnIdle { busy = false }
        slider.performClick()
        compose.onNodeWithText("Разрешить").assertDoesNotExist()
        slider.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Разрешить").assertExists()

        compose.runOnIdle { request = request.copy(id = "two", model = "Другой телефон") }
        compose.onNodeWithText("Разрешить").assertDoesNotExist()
        slider.performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertTrue(decisions.isEmpty()) }
        click("Разрешить")
        compose.runOnIdle { assertEquals(listOf("two" to true), decisions) }
    }

    @Test
    fun previousInstallationsStaySeparateAndBackupAfterMergeIsOptional() {
        val current = LinkedDevice("Pixel 9a", true, 1000, 2000, id = 1)
        val previous = LinkedDevice("Старый телефон", false, 1000, 2000, id = 2)
        val status = DeviceStatus(
            "wallet", listOf(current), emptyList(), ProfileProtectionStatus(true, false),
            previousDevices = listOf(previous),
        )
        var dark by mutableStateOf(false)
        var opens = 0

        screen(dark = { dark }) {
            DevicesContent(
                status, true, {}, {}, {}, {},
                saveRecoveryFile = { opens++ },
                afterMerge = true,
            )
        }

        compose.onNodeWithText("Профили объединены").assertExists()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle {
            assertEquals(0, opens)
            dark = true
        }

        compose.onNodeWithText("Профили объединены").assertDoesNotExist()
        compose.onNodeWithText("Других подключений нет").assertExists()
        compose.onNodeWithText("Прежние установки").assertExists()
        click("Старый телефон")
        compose.onNodeWithText("У этой установки нет доступа", substring = true).assertExists()
        click("Понятно")

        click("Резервный файл")
        click("Создать новый файл")
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun recoveryExplainsReplacementBeforeOpeningTheFilePicker() {
        val current = LinkedDevice("Pixel 9a", true, 1000, 2000)
        var protection by mutableStateOf(ProfileProtectionStatus(false, false))
        var opens = 0

        screen(dark = { protection.enabled }) {
            val status = DeviceStatus("wallet", listOf(current), emptyList(), protection)
            DevicesContent(status, true, {}, {}, {}, {}, saveRecoveryFile = { opens++ })
        }

        compose.onNodeWithText("Других подключений нет").assertExists()
        click("Резервный файл")
        compose.onNodeWithText("Создать резервный файл").assertExists()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle {
            assertEquals(0, opens)
            protection = ProfileProtectionStatus(true, false)
        }

        click("Резервный файл")
        compose.onNodeWithText("Нужен новый файл").assertExists()
        click("Создать новый файл")
        compose.runOnIdle {
            assertEquals(1, opens)
            protection = ProfileProtectionStatus(true, true)
        }

        click("Резервный файл")
        compose.onNodeWithText("После замены прежний файл перестанет действовать.").assertExists()
        capture("devices-file-dark", dialog = true)
        click("Создать новый файл")
        compose.runOnIdle { assertEquals(2, opens) }
    }

    @Test
    fun additionalRequestsCannotBeMixedUpWithAChangedOrMissingMergeTarget() {
        val current = LinkedDevice("Pixel 9a", true, 1000, 2000)
        val time = System.currentTimeMillis()
        val login = PendingProfileDevice("first", model = "Galaxy S24", createdAt = time - 1000)
        val merge = PendingProfileDevice("second", createdAt = time, mergeToken = UUID.randomUUID().toString())
        val status = DeviceStatus("wallet", listOf(current), emptyList(), ProfileProtectionStatus(true, true))
        var requests by mutableStateOf(listOf(login, merge))
        val decisions = mutableListOf<Pair<String, Boolean>>()

        screen {
            Box(Modifier.width(320.dp)) {
                DevicesContent(
                    status.copy(pendingDevices = requests), true, {}, {}, {}, {},
                    saveRecoveryFile = {},
                    decideDevice = { pending, allowed -> decisions.add(pending.id to allowed) },
                )
            }
        }

        click("Объединение профилей")
        val slider = compose.onNodeWithContentDescription("Объединить профили")
        slider.assertIsNotEnabled()
        compose.onNodeWithText("Адрес профиля не получен", substring = true).assertExists()
        capture("merge-missing", dialog = true)

        click("Отклонить запрос")
        compose.runOnIdle {
            assertEquals(listOf(merge.id to false), decisions)
            requests = listOf(merge.copy(mergeTarget = "target-address"))
        }

        click("Проверить запрос")
        compose.onNodeWithText("При отказе импорт отменится", substring = true).assertExists()
        compose.onNodeWithText("повторно подтвердить вход", substring = true).assertExists()
        slider.assertIsEnabled()

        compose.runOnIdle { requests = listOf(login) }
        slider.assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, decisions.size) }
    }

    @Test
    fun trustedMergeShowsTheFullAddressAndRequiresACompleteSwipe() {
        val time = System.currentTimeMillis()
        val target = "TDemo7kQ4mR8sVp2Xa9cE3nB5gJ6hYwZt1"
        val request = PendingProfileDevice(
            id = "merge",
            model = "Samsung Galaxy S24",
            ip = "203.0.113.42",
            city = "Казань",
            country = "Россия",
            createdAt = time,
            mergeToken = UUID.randomUUID().toString(),
            mergeTarget = target,
        )
        val status = DeviceStatus(
            wallet = "wallet-address",
            devices = listOf(LinkedDevice("Google Pixel 9a", true, time, time)),
            alerts = emptyList(),
            protection = ProfileProtectionStatus(true, true),
            pendingDevices = listOf(request),
        )
        var dark by mutableStateOf(false)
        val decisions = mutableListOf<Pair<String, Boolean>>()

        screen(dark = { dark }) {
            DevicesContent(
                status, true, {}, {}, {}, {},
                saveRecoveryFile = {},
                decideDevice = { pending, allowed -> decisions.add(pending.id to allowed) },
            )
        }

        click("Проверить запрос")
        val title = compose.onNodeWithText("Объединить профили?")
        val address = compose.onNodeWithText(target)
        val warning = compose.onNodeWithText("Резервный файл этого профиля перестанет действовать", substring = true)
        val slider = compose.onNodeWithContentDescription("Объединить профили")
        val elements = listOf(title, address, warning, slider)

        title.assertIsDisplayed()
        address.assertIsDisplayed()
        warning.assertExists()
        capture("merge-route-light", dialog = true)
        val light = elements.map { it.fetchSemanticsNode().boundsInRoot }

        compose.runOnIdle { dark = true }
        capture("merge-route-dark", dialog = true)
        assertEquals(light, elements.map { it.fetchSemanticsNode().boundsInRoot })

        slider.performScrollTo().assertIsDisplayed()
        capture("merge-swipe-dark", dialog = true)

        slider.performClick()
        slider.performTouchInput {
            swipe(Offset(centerY, centerY), center)
            swipe(center, centerRight)
        }
        compose.runOnIdle { assertTrue(decisions.isEmpty()) }

        slider.performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }
        slider.assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(request.id to true), decisions) }
    }

    @Test
    fun incomingMergeCanBeReviewedOrDismissedWithoutConsent() {
        val request = PendingProfileDevice(
            id = "incoming",
            model = "Samsung Galaxy S24",
            createdAt = System.currentTimeMillis(),
            mergeToken = UUID.randomUUID().toString(),
            mergeTarget = "TDemo7kQ4mR8sVp2Xa9cE3nB5gJ6hYwZt1",
        )
        val status = DeviceStatus("wallet", emptyList(), emptyList(), pendingDevices = listOf(request))
        var current by mutableStateOf(status)
        var busy by mutableStateOf(true)
        var opened = false
        val decisions = mutableListOf<Pair<String, Boolean>>()

        screen {
            LoginWarningContent(
                status = current,
                busy = busy,
                openDevices = { opened = true },
                decideDevice = { pending, allowed -> decisions.add(pending.id to allowed) },
                acknowledge = { error("Unexpected acknowledgement") },
            )
        }

        val slider = compose.onNodeWithContentDescription("Объединить профили")
        slider.assertIsNotEnabled()
        compose.onNodeWithText("Отклонить запрос").assertIsNotEnabled()
        compose.onNodeWithText("Резервный файл этого профиля", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Объединение необратимо", substring = true).assertExists()

        compose.runOnIdle { busy = false }
        capture("merge-overlay", dialog = true)

        click("Устройство")
        compose.runOnIdle { assertTrue(opened) }

        slider.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Объединить").assertExists()

        val changed = request.copy(mergeTarget = "updated-target")
        compose.runOnIdle { current = status.copy(pendingDevices = listOf(changed)) }
        compose.onNodeWithText("Объединить").assertDoesNotExist()
        compose.onNodeWithText("updated-target").assertExists()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        slider.assertDoesNotExist()

        val next = changed.copy(id = "next")
        compose.runOnIdle {
            assertTrue(decisions.isEmpty())
            current = status.copy(pendingDevices = listOf(next))
        }

        slider.performSemanticsAction(SemanticsActions.OnClick)
        click("Объединить")
        compose.runOnIdle { assertEquals(listOf(next.id to true), decisions) }
    }

    @Test
    fun recoveryFileRequiresASeparatePasswordAndMatchingConfirmation() {
        val password = UUID.randomUUID().toString()
        var submitted: CharArray? = null

        screen { ProfileRecoveryFileDialog(dismiss = {}, confirm = { submitted = it }) }
        compose.onNodeWithText("Забыли пароль?").assertDoesNotExist()
        val save = compose.onNodeWithText("Сохранить файл")
        save.assertIsNotEnabled()

        val first = compose.onNodeWithText("Новый пароль")
        first.performTextInput(password)
        first.performImeAction()

        val repeat = compose.onNodeWithText("Повторите пароль")
        repeat.assertIsFocused()
        repeat.performTextInput(password.dropLast(1))

        compose.onNodeWithText("Пароли не совпадают", substring = true).assertExists()
        save.assertIsNotEnabled()

        repeat.performTextReplacement(password)
        compose.onNodeWithText("Пароли совпадают").assertExists()
        repeat.performImeAction()
        save
            .assertIsEnabled()
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        compose.runOnIdle {
            assertTrue(password.toCharArray().contentEquals(submitted))
            submitted?.fill('\u0000')
        }
    }

    @Test
    fun closingRecoveryFileCancelsTheProviderNameQuery() {
        val started = AtomicBoolean()
        val cancelled = AtomicBoolean()
        val releaseQuery = CountDownLatch(1)
        val provider = object : ContentProvider() {
            override fun onCreate() = true

            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                queryArgs: Bundle?,
                cancellationSignal: CancellationSignal?,
            ): Cursor? {
                cancellationSignal?.setOnCancelListener {
                    cancelled.set(true)
                    releaseQuery.countDown()
                }
                started.set(true)
                releaseQuery.await(10, TimeUnit.SECONDS)

                return null
            }

            override fun query(
                uri: Uri,
                projection: Array<out String>?,
                selection: String?,
                selectionArgs: Array<out String>?,
                sortOrder: String?,
            ): Cursor? = error("Expected the query overload with a cancellation signal")

            override fun getType(uri: Uri): String? = null
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        }

        val resolver = ContentResolver.wrap(provider)
        val context = object : ContextWrapper(compose.activity) {
            override fun getContentResolver() = resolver
        }
        var showing by mutableStateOf(true)
        try {
            screen {
                CompositionLocalProvider(LocalContext provides context) {
                    if (showing) {
                        ProfileRecoveryFileDialog(
                            fileToOpen = Uri.parse("content://profpay-fixture/recovery"),
                            dismiss = { showing = false },
                            confirm = {},
                        )
                    }
                }
            }

            compose.waitUntil(5_000) { started.get() }
            compose.runOnIdle { showing = false }
            compose.waitUntil(5_000) { cancelled.get() }
        } finally {
            releaseQuery.countDown()
        }
    }

    @Test
    fun recoveryFileOpensWithOnePasswordInDarkTheme() {
        val password = UUID.randomUUID().toString()
        var submitted: CharArray? = null

        screen(dark = { true }) {
            ProfileRecoveryFileDialog(fileToOpen = Uri.EMPTY, dismiss = {}, confirm = { submitted = it })
        }

        compose.onNodeWithText("Повторите пароль").assertDoesNotExist()
        val open = compose.onNodeWithText("Восстановить доступ")
        open.assertIsNotEnabled()

        val field = compose.onNodeWithText("Пароль от файла")
        field.performTextInput(password)
        field.performImeAction()

        compose.onNodeWithContentDescription("Показать пароль").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Скрыть пароль").performClick()
        click("Забыли пароль?")
        val hint = compose.onNodeWithText("Если у вас остался доверенный телефон", substring = true)
        hint.performScrollTo().assertIsDisplayed()
        click("Забыли пароль?")
        hint.assertDoesNotExist()
        compose.runOnIdle { assertTrue(submitted == null) }

        open
            .assertIsEnabled()
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        compose.runOnIdle {
            assertTrue(password.toCharArray().contentEquals(submitted))
            submitted?.fill('\u0000')
        }
    }

    @Test
    fun accountCopiesUnshortenedIdAndHandlesMissingTelegramData() {
        var profile by mutableStateOf(linked.copy(telegramId = 0L))
        var dark by mutableStateOf(false)
        var appId: String? = null

        screen(dark = { dark }) {
            AccountScreen(
                state = ProfileState.Ready(profile),
                onBack = {},
                frame = settingsFrame(),
                onLink = { appId = it },
            )
        }

        compose.onNodeWithText("@alex_demo").assertDoesNotExist()
        compose.onNodeWithText("Аккаунт ProfPay").assertIsDisplayed()
        capture("unlinked")
        click("Привязать Telegram")
        compose.runOnIdle {
            assertEquals(linked.appId, appId)
            profile = linked
        }

        compose.onNodeWithText("Telegram привязан").performScrollTo().assertIsDisplayed()
        capture("account")
        click("a820cd…578bd2")

        compose.runOnIdle {
            val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
            assertEquals(linked.appId, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            profile = linked.copy(username = null)
            dark = true
        }
        compose.onNodeWithText("Не указано").performScrollTo().assertIsDisplayed()
        click("482 106 357")
        compose.runOnIdle {
            val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
            assertEquals("482106357", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        }
    }

    @Test
    fun securityCardsKeepTheirBoundsAndActionsInBothThemes() {
        var dark by mutableStateOf(false)
        val actions = mutableListOf<String>()

        screen(dark = { dark }) {
            TestSettingsSecurityRoute(
                goToBack = { actions.add("back") },
                goToLock = { actions.add("pin") },
                goToEmergency = { actions.add("emergency") },
                goToDevices = { actions.add("devices") },
                goToBackups = { actions.add("copies") },
            )
        }

        val labels = listOf("Активные устройства", "Копии кошельков", "Биометрия", "Сменить PIN-код", "Экстренный доступ")

        fun bounds() = labels.map { label ->
            compose
                .onNodeWithText(label)
                .assertIsDisplayed()
                .fetchSemanticsNode()
                .boundsInRoot
        }

        val window = compose.activity.window
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        capture("security-devices-light")
        compose.runOnIdle { assertTrue(bars.isAppearanceLightStatusBars) }

        val light = bounds()
        val (devices, copies, biometric, pin, emergency) = light
        assertEquals(devices.top, copies.top)
        assertEquals(devices.bottom, copies.bottom)
        assertTrue(devices.right < copies.left)
        assertTrue(kotlin.math.abs(devices.width - copies.width) <= 1f)

        assertTrue(copies.bottom < biometric.top)
        assertEquals(biometric.left, pin.left)
        assertEquals(biometric.right, pin.right)
        assertTrue(biometric.bottom <= pin.top && pin.bottom < emergency.top)

        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot
        assertTrue(emergency.bottom < navigation.top)

        compose.runOnIdle { dark = true }
        capture("security-devices-dark")
        compose.runOnIdle { assertTrue(!bars.isAppearanceLightStatusBars) }
        assertEquals(light, bounds())

        compose.onNodeWithText("Активные устройства").performClick()
        compose.onNodeWithText("Копии кошельков").performClick()
        compose.onNodeWithText("Биометрия").assertIsOn().performClick()
        compose.onNodeWithText("Биометрия").assertIsOff()
        compose.onNodeWithText("Сменить PIN-код").performClick()
        compose.onNodeWithText("Экстренный доступ").performClick()

        compose.runOnIdle { dark = false }
        compose.onNodeWithText("Биометрия").assertIsOff().performClick()
        compose.onNodeWithText("Биометрия").assertIsOn()

        compose.onNodeWithText("Активные устройства").performClick()
        compose.onNodeWithText("Копии кошельков").performClick()
        compose.onNodeWithText("Сменить PIN-код").performClick()
        compose.onNodeWithText("Экстренный доступ").performClick()
        compose.onNodeWithContentDescription("Назад").performClick()

        compose.runOnIdle {
            val expected = listOf("devices", "copies", "pin", "emergency")
            assertEquals(expected + expected + "back", actions)
            assertTrue(preferences.getBoolean(BIOMETRIC_LOGIN, false))
        }
    }

    @Test
    fun narrowSecurityCardsKeepTheirTitlesAndDescriptionsOnTwoLines() {
        screen {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 760.dp))) {
                TestSettingsSecurityRoute(
                    goToBack = {},
                    goToLock = {},
                    goToDevices = {},
                    goToBackups = {},
                )
            }
        }

        val devices = compose.onNodeWithText("Активные устройства").fetchSemanticsNode().boundsInRoot
        val copies = compose.onNodeWithText("Копии кошельков").fetchSemanticsNode().boundsInRoot
        assertEquals(devices.height, copies.height)
        assertTrue(devices.right < copies.left)

        capture("security-duet-narrow")
        val captions = listOf(
            "Активные устройства",
            "Копии кошельков",
            "Входы и файл\nпрофиля",
            "Файл .ppwallet\nи Google Drive",
        )

        for (caption in captions) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose
                .onNodeWithText(caption, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

            val layout = layouts.single()
            assertEquals(caption, 2, layout.lineCount)
            assertTrue("Текст не поместился в карточку «$caption»", !layout.hasVisualOverflow)
        }
    }

    @Test
    fun largeTextStacksSecurityCardsAndKeepsBothDestinationsReachable() {
        val actions = mutableListOf<String>()

        screen {
            val density = Density(LocalDensity.current.density, fontScale = 1.3f)
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.width(320.dp)) {
                    TestSettingsSecurityRoute(
                        goToBack = {},
                        goToLock = { actions.add("pin") },
                        goToDevices = { actions.add("devices") },
                        goToBackups = { actions.add("copies") },
                        goToEmergency = { actions.add("emergency") },
                    )
                }
            }
        }

        val devices = compose
            .onNodeWithText("Активные устройства")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val copies = compose
            .onNodeWithText("Копии кошельков")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(devices.bottom < copies.top)
        assertEquals(devices.width, copies.width)
        capture("security-duet-large-text")

        click("Активные устройства")
        click("Копии кошельков")
        click("Сменить PIN-код")
        tapAboveNavigation("Экстренный доступ")

        compose.runOnIdle { assertEquals(listOf("devices", "copies", "pin", "emergency"), actions) }
    }

    @Test
    fun compactSecurityKeepsPinAndDeviceAccessOfflineWithoutBiometry() {
        preferences.edit { putBoolean(BIOMETRY_HIDDEN, true) }
        var deviceOpens = 0
        var pinOpens = 0

        screen {
            val density = Density(LocalDensity.current.density, fontScale = 1.3f)
            CompositionLocalProvider(LocalDensity provides density) {
                ConnectionHost(state = ConnectionState(internet = false), onRetry = {}) {
                    Box(Modifier.width(320.dp)) {
                        TestSettingsSecurityRoute(
                            goToBack = {},
                            goToLock = { pinOpens++ },
                            goToDevices = { deviceOpens++ },
                        )
                    }
                }
            }
        }

        compose.onNodeWithContentDescription("Нет интернета").assertIsDisplayed()
        compose.onNodeWithText("Биометрия").assertDoesNotExist()
        compose.onNodeWithText("На случай угрозы").assertDoesNotExist()
        compose.onNodeWithText("Экстренный доступ").assertDoesNotExist()
        capture("security-devices-compact")

        compose.onNodeWithText("Копии кошельков").assertDoesNotExist()
        click("Активные устройства")
        click("Сменить PIN-код")
        compose.runOnIdle {
            assertEquals(1, deviceOpens)
            assertEquals(1, pinOpens)
        }
    }

    @Test
    fun amlAndBiometryKeepExistingPreferencesAcrossNavigation() {
        var security by mutableStateOf(false)
        var dark by mutableStateOf(false)
        var pin = false
        val repository = AutoAmlSettingsRepositoryImpl(preferences)
        val viewModel = SettingsViewModel(mock(SettingsLocalRepository::class.java), repository)

        screen(dark = { dark }) {
            if (security) {
                TestSettingsSecurityRoute(goToBack = { security = false }, goToLock = { pin = true })
            } else {
                SettingsAmlRoute(
                    viewModel = viewModel,
                    availability = AutoAmlAvailability.AVAILABLE,
                    frame = settingsFrame(),
                    goToBack = { security = true },
                )
            }
        }

        capture("aml")
        compose.onNodeWithText("Автопроверка AML").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("Автопроверка AML").assertIsOff()
        assertEquals(false, preferences.getBoolean(AutoAmlPreferences.ENABLED_KEY, true))
        val disabledAt = preferences.getLong("auto_aml_history_since", 0)
        assertTrue(disabledAt > 0)
        compose.runOnIdle { dark = true }
        compose.onNodeWithContentDescription("Назад").performClick()

        capture("security")
        compose
            .onNodeWithText("Биометрия")
            .performScrollTo()
            .assertIsOn()
            .performClick()

        compose.onNodeWithText("Биометрия").assertIsOff()
        assertEquals(false, preferences.getBoolean(BIOMETRIC_LOGIN, true))
        click("Сменить PIN-код")
        compose.runOnIdle { assertTrue(pin) }

        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Автопроверка AML").assertIsOff().performClick()
        compose.onNodeWithText("Автопроверка AML").assertIsOn()
        assertTrue(preferences.getBoolean(AutoAmlPreferences.ENABLED_KEY, false))
        assertTrue(preferences.getLong("auto_aml_history_since", 0) > disabledAt)
        preferences.edit { putBoolean(BIOMETRY_HIDDEN, true) }
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Биометрия").assertDoesNotExist()
        compose.onNodeWithText("Сменить PIN-код").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notificationChannelsAreIndependentAndLinkReceivesCurrentAppId() {
        var profile by mutableStateOf(linked)
        var telegram by mutableStateOf(true)
        var dark by mutableStateOf(true)
        var opened = false
        var serviceOpened = false
        var appId: String? = null

        screen(dark = { dark }) {
            NotificationsScreen(
                state = ProfileState.Ready(profile),
                appEnabled = true,
                privateNotices = true,
                telegramEnabled = telegram,
                onTelegramChange = { telegram = it },
                onBack = {},
                onLink = { appId = it },
                onSystemSettings = { opened = true },
                serviceVisible = true,
                onServiceSettings = { serviceOpened = true },
                frame = settingsFrame(),
            )
        }

        compose.onNodeWithText("С двумя PIN вы увидите", substring = true).assertExists()
        capture("notifications")
        click("Статус фоновой доставки")
        compose.runOnIdle {
            assertTrue(serviceOpened)
            assertEquals(false, opened)
        }

        click("В Telegram")
        compose.runOnIdle { dark = false }
        compose.onNodeWithText("В Telegram").assertIsOff()
        compose.onNodeWithText("В приложении").performScrollTo().assertIsOn().performClick()
        compose.runOnIdle {
            assertTrue(opened)
            profile = linked.copy(telegramId = null)
        }
        compose.onNodeWithText("В Telegram").assertDoesNotExist()
        click("Привязать Telegram")
        compose.runOnIdle { assertEquals(linked.appId, appId) }
    }

    @Test
    fun restrictedAmlModesKeepThePreviousAutoCheckChoice() {
        var availability by mutableStateOf(AutoAmlAvailability.AVAILABLE)
        var changes = 0

        screen(dark = { true }) {
            AmlSettingsScreen(
                availability = availability,
                enabled = true,
                onEnabledChange = { changes++ },
                onBack = {},
                frame = settingsFrame(),
            )
        }

        val auto = compose.onNodeWithText("Автопроверка AML")
        auto.assertIsOn()

        compose.runOnIdle { availability = AutoAmlAvailability.SECOND_PIN_ENABLED }
        auto.assertDoesNotExist()
        compose.onNodeWithText("После отключения второго входа", substring = true).assertExists()

        compose.runOnIdle { availability = AutoAmlAvailability.HIDDEN_WALLET }
        auto.assertDoesNotExist()
        compose.onNodeWithText("Проверку можно заказать вручную в деталях перевода.").assertExists()

        compose.runOnIdle { availability = AutoAmlAvailability.AVAILABLE }
        auto.assertIsOn()
        compose.runOnIdle { assertEquals(0, changes) }
    }

    @Test
    fun pinChangeProvidesBackNavigationAndKeypad() {
        var back = false
        var key: String? = null

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                PinScreenLayout(
                    prompt = "Новый\nPIN-код",
                    enteredDigits = 0,
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = { back = true },
                    onDigit = { key = it.toString() },
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithText("Смена PIN-кода").assertIsDisplayed()
        capture("pin")
        compose.onNodeWithText("0").assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.runOnIdle {
            assertEquals("0", key)
            assertTrue(back)
        }
    }

    @Test
    fun replacingFileChecksPasswordLimitsAndDiscardsInputOnCancel() {
        var showing by mutableStateOf(true)
        var submissions = 0

        screen {
            if (showing) {
                ProfileRecoveryFileDialog(replacing = true, dismiss = { showing = false }) { submissions++ }
            }
        }

        val save = compose.onNodeWithText("Сохранить файл")
        val first = compose.onNodeWithText("Новый пароль")
        val repeat = compose.onNodeWithText("Повторите пароль")
        compose.onNodeWithText("После сохранения нового файла", substring = true).assertExists()

        val password = UUID.randomUUID().toString().repeat(4)
        first.performTextInput(password.take(14))
        repeat.performTextInput(password.take(14))
        compose.onNodeWithText("Нужно хотя бы 15 символов").assertExists()
        save.assertIsNotEnabled()

        first.performTextReplacement(" ".repeat(15))
        repeat.performTextReplacement(" ".repeat(15))
        save.assertIsNotEnabled()

        first.performTextReplacement(password)
        repeat.performTextReplacement(password.take(128))
        compose.onNodeWithText("128 / 128").assertExists()
        save.assertIsEnabled()
        click("Отмена")
        first.assertDoesNotExist()

        compose.runOnIdle { showing = true }
        compose.onNodeWithText("0 / 128").assertExists()
        save.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle {
            assertTrue(!showing)
            assertEquals(0, submissions)
        }
    }

    @Test
    fun recoveryPasswordsKeepLayoutAcrossThemesAndFitLongNames() {
        var dark by mutableStateOf(false)
        var fileName by mutableStateOf<String?>(null)

        // Снимаем только содержимое с тестовым вводом. Защита окна приложения всегда включена.
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.onSurfaceVariant),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)) {
                        key(fileName) {
                            ProfileRecoveryFileScreen(
                                fileName = fileName,
                                replacing = false,
                                minLength = ProfileRecoveryFile.MIN_PASSWORD,
                                maxLength = ProfileRecoveryFile.MAX_PASSWORD,
                                dismiss = {},
                                confirm = {},
                            )
                        }
                    }
                }
            }
        }

        fun compareThemes(action: String, name: String) {
            val button = compose.onNodeWithText(action)
            compose.mainClock.advanceTimeBy(500)
            button.performScrollTo().assertIsDisplayed()
            val bounds = button.fetchSemanticsNode().boundsInRoot
            capture("backup-$name-light")

            compose.runOnIdle { dark = true }
            compose.mainClock.advanceTimeBy(500)
            button.assertIsDisplayed()
            assertEquals(bounds, button.fetchSemanticsNode().boundsInRoot)
            capture("backup-$name-dark")
            button.performScrollTo().assertIsDisplayed().assertIsEnabled()
        }

        val password = UUID.randomUUID().toString().take(15)
        compose.onNodeWithText("Новый пароль").performTextInput(password)
        val repeat = compose.onNodeWithText("Повторите пароль")
        repeat.performTextInput(password.dropLast(1))
        repeat.performImeAction()
        capture("backup-mismatch")

        repeat.performTextReplacement(password)
        compareThemes("Сохранить файл", "save")

        compose.runOnIdle {
            dark = false
            fileName = "ProfPay-profile.ppprofile"
        }
        compose.onNodeWithText("Пароль от файла").performTextInput(password)
        compose.onNodeWithText("Пароль от файла").performImeAction()
        compareThemes("Восстановить доступ", "open")

        click("Забыли пароль?")
        compose.onNodeWithText("Если у вас остался доверенный телефон", substring = true).performScrollTo().assertIsDisplayed()
        capture("backup-help")

        val longName = "ProfPay".repeat(18) + ".ppprofile"
        compose.runOnIdle { fileName = longName }
        compose.onNodeWithText(longName).performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText("Восстановить доступ")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    private fun screen(dark: () -> Boolean = { false }, content: @Composable () -> Unit) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark()) {
                Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.Settings) {} }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        content()
                    }
                }
            }
        }
    }

    @Composable
    private fun DevicesContent(
        status: DeviceStatus,
        securityEnabled: Boolean,
        onBack: () -> Unit,
        refresh: (String?) -> Unit,
        openSettings: () -> Unit,
        openReserve: () -> Unit,
        saveRecoveryFile: (() -> Unit)? = null,
        decideDevice: (PendingProfileDevice, Boolean) -> Unit = { _, _ -> },
        afterMerge: Boolean = false,
        error: Boolean = false,
    ) {
        DevicesScreen(
            status = status,
            busy = false,
            error = error,
            frame = settingsFrame(),
            sessionKey = null,
            securityEnabled = securityEnabled,
            showSystemSettings = WalletSpace.current == WalletSpace.Primary,
            onBack = onBack,
            refresh = refresh,
            openSettings = openSettings,
            openReserve = openReserve,
            saveRecoveryFile = saveRecoveryFile,
            decideDevice = decideDevice,
            afterMerge = afterMerge,
        )
    }

    private fun tapAboveNavigation(label: String) {
        val item = compose.onNodeWithText(label).performScrollTo()
        val navigation = compose.onNodeWithContentDescription("Настройки").fetchSemanticsNode().boundsInRoot

        // performScrollTo учитывает границы списка, но плавающая панель находится поверх него.
        if (item.fetchSemanticsNode().boundsInRoot.bottom >= navigation.top) {
            compose.onRoot().performTouchInput {
                swipeUp(startY = height * .65f, endY = height * .44f)
            }
        }

        assertTrue(item.fetchSemanticsNode().boundsInRoot.bottom < navigation.top)
        item.assertIsDisplayed().performClick()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun capture(name: String, dialog: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("captureSettings") != "true") return

        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val bitmap = if (dialog) {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            // Системное окно анимируется независимо от тестовых часов Compose.
            automation.waitForIdle(400, 4_000)
            automation.takeScreenshot()
        } else {
            compose.onRoot().captureToImage().asAndroidBitmap()
        }
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
