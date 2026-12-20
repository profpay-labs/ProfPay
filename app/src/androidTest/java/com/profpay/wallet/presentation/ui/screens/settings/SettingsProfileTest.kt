package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.data.user.dto.DeviceStatus
import com.profpay.data.user.dto.LinkedDevice
import com.profpay.data.user.dto.LoginAlert
import com.profpay.data.user.dto.PendingProfileDevice
import com.profpay.data.user.dto.ProfileProtectionStatus
import com.profpay.wallet.PrefKeys.AUTO_CHECK_AML
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.connection.ConnectionUi
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.settings.ProfileRecoveryFileContent
import com.profpay.wallet.presentation.ui.feature.settings.ProfileRecoveryFileDialog
import com.profpay.wallet.presentation.ui.navigation.BottomBarTab
import com.profpay.wallet.presentation.ui.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.screens.lockScreen.PinScreenLayout
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.settings.DevicesState
import com.profpay.wallet.presentation.viewmodel.settings.ProfileState
import com.profpay.wallet.presentation.viewmodel.settings.SettingsProfile
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class SettingsProfileTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val linked = SettingsProfile(10428, "a820cd1234567890578bd2", 482106357, "@alex_demo")
    private val preferences by lazy {
        val activity = compose.activity
        activity.getSharedPreferences(activity.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
    }
    private lateinit var saved: Map<String, Boolean?>

    @Before
    fun setDefaults() {
        saved = listOf(AUTO_CHECK_AML, BIOMETRIC_LOGIN, BIOMETRY_HIDDEN).associateWith {
            if (preferences.contains(it)) preferences.getBoolean(it, false) else null
        }
        preferences.edit { saved.keys.forEach { remove(it) } }
    }

    @After
    fun restoreSettings() {
        preferences.edit {
            saved.forEach { (key, value) ->
                if (value == null) remove(key) else putBoolean(key, value)
            }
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
                state = DevicesState(status),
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
        var ui by mutableStateOf(DevicesState(status))

        screen(dark = { dark }) {
            DevicesContent(ui, false, {}, {}, {}, {})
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
            ui = DevicesState(status, error = true)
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
        var theme by mutableStateOf(ThemeViewModel.THEME_LIGHT)
        val opened = mutableListOf<String>()

        screen(dark = { theme == ThemeViewModel.THEME_DARK }) {
            SettingsContent(
                currentTheme = theme,
                onThemeSelected = { theme = it },
                onAccount = { opened.add("profile") },
                onAml = { opened.add("aml") },
                onNotifications = { opened.add("notifications") },
                onSecurity = { opened.add("security") },
                profileState = ProfileState.Ready(linked),
                appNotifications = true,
                telegramNotifications = true,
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
        compose.runOnIdle { assertEquals(ThemeViewModel.THEME_LIGHT, theme) }

        click("Тема")
        compose.onNodeWithText("Тёмная").performClick()
        compose.runOnIdle { assertEquals(ThemeViewModel.THEME_DARK, theme) }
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
                DevicesState(status), true, {}, {}, {}, {},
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
                DevicesState(status), true, {}, {}, {}, {},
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
            DevicesContent(DevicesState(status), true, {}, {}, {}, {}, saveRecoveryFile = { opens++ })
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
                    DevicesState(status.copy(pendingDevices = requests)), true, {}, {}, {}, {},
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
                DevicesState(status), true, {}, {}, {}, {},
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
        var appId: String? = null

        screen {
            AccountContent(ProfileState.Ready(profile), onBack = {}, onLink = { appId = it })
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
            SettingsSecurityScreen(
                goToBack = { actions.add("back") },
                goToLock = { actions.add("pin") },
                goToEmergency = { actions.add("emergency") },
                goToDevices = { actions.add("devices") },
            )
        }

        val labels = listOf("Активные устройства", "Биометрия", "Сменить PIN", "Экстренный доступ")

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
        assertEquals(light[1].top, light[2].top)
        assertEquals(light[1].bottom, light[2].bottom)
        assertTrue(light[1].right < light[2].left)
        assertTrue(light[0].bottom < light[1].top && light[2].bottom < light[3].top)

        compose.onNodeWithText("Активные устройства").performClick()
        compose.onNodeWithText("Биометрия").assertIsOn().performClick()
        compose.onNodeWithText("Биометрия").assertIsOff()
        compose.onNodeWithText("Сменить PIN").performClick()
        compose.onNodeWithText("Экстренный доступ").performClick()

        compose.runOnIdle { dark = true }
        compose.onNodeWithText("Биометрия").assertIsOff().performClick()
        compose.onNodeWithText("Биометрия").assertIsOn()
        capture("security-devices-dark")
        compose.runOnIdle { assertTrue(!bars.isAppearanceLightStatusBars) }

        assertEquals(light, bounds())
        compose.onNodeWithText("Управлять").performClick()
        compose.onNodeWithText("Сменить PIN").performClick()
        compose.onNodeWithText("Экстренный доступ").performClick()
        compose.onNodeWithContentDescription("Назад").performClick()

        compose.runOnIdle {
            assertEquals(listOf("devices", "pin", "emergency", "devices", "pin", "emergency", "back"), actions)
            assertTrue(preferences.getBoolean(BIOMETRIC_LOGIN, false))
        }
    }

    @Test
    fun compactSecurityKeepsPinAndDeviceAccessOfflineWithoutBiometry() {
        preferences.edit { putBoolean(BIOMETRY_HIDDEN, true) }
        var deviceOpens = 0
        var pinOpens = 0
        val offline = ConnectionUi(ConnectionIssue.Internet, {}, {})

        screen {
            val density = Density(LocalDensity.current.density, fontScale = 1.3f)
            CompositionLocalProvider(LocalDensity provides density, LocalConnection provides offline) {
                Box(Modifier.width(320.dp)) {
                    SettingsSecurityScreen(
                        goToBack = {},
                        goToLock = { pinOpens++ },
                        goToDevices = { deviceOpens++ },
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Нет интернета").assertIsDisplayed()
        compose.onNodeWithText("Биометрия").assertDoesNotExist()
        compose.onNodeWithText("На случай угрозы").assertDoesNotExist()
        compose.onNodeWithText("Экстренный доступ").assertDoesNotExist()
        capture("security-devices-compact")

        click("Управлять")
        click("Сменить PIN-код")
        compose.runOnIdle {
            assertEquals(1, deviceOpens)
            assertEquals(1, pinOpens)
        }
    }

    @Test
    fun amlAndBiometryKeepExistingPreferencesAcrossNavigation() {
        var security by mutableStateOf(false)
        var pin = false

        screen {
            if (security) {
                SettingsSecurityScreen(goToBack = { security = false }, goToLock = { pin = true })
            } else {
                SettingsAmlScreen(goToBack = { security = true })
            }
        }

        capture("aml")
        compose.onNodeWithText("Автопроверка AML").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("Автопроверка AML").assertIsOff()
        assertEquals(false, preferences.getBoolean(AUTO_CHECK_AML, true))
        compose.onNodeWithContentDescription("Назад").performClick()

        capture("security")
        compose
            .onNodeWithText("Биометрия")
            .performScrollTo()
            .assertIsOn()
            .performClick()

        compose.onNodeWithText("Биометрия").assertIsOff()
        assertEquals(false, preferences.getBoolean(BIOMETRIC_LOGIN, true))
        click("Сменить PIN")
        compose.runOnIdle { assertTrue(pin) }

        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Автопроверка AML").assertIsOff()
        preferences.edit { putBoolean(BIOMETRY_HIDDEN, true) }
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Биометрия").assertDoesNotExist()
        compose.onNodeWithText("Сменить PIN-код").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notificationChannelsAreIndependentAndLinkReceivesCurrentAppId() {
        var profile by mutableStateOf(linked)
        var telegram by mutableStateOf(true)
        var opened = false
        var serviceOpened = false
        var appId: String? = null

        screen(dark = { true }) {
            NotificationsContent(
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
                            ProfileRecoveryFileContent(fileName, replacing = false, dismiss = {}, confirm = {})
                        }
                    }
                }
            }
        }

        fun compareThemes(action: String, name: String) {
            val button = compose.onNodeWithText(action)
            val bounds = button.fetchSemanticsNode().boundsInRoot
            capture("backup-$name-light")

            compose.runOnIdle { dark = true }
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
