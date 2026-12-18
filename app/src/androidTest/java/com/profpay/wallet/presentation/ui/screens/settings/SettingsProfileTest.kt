package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.wallet.PrefKeys.AUTO_CHECK_AML
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.navigation.BottomBarTab
import com.profpay.wallet.presentation.ui.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.screens.lockScreen.PinScreenLayout
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.settings.ProfileState
import com.profpay.wallet.presentation.viewmodel.settings.SettingsProfile
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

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
        compose.onNodeWithText("Вход по биометрии").performScrollTo().assertIsOn().performClick()
        compose.onNodeWithText("Вход по биометрии").assertIsOff()
        assertEquals(false, preferences.getBoolean(BIOMETRIC_LOGIN, true))
        click("Сменить PIN-код")
        compose.runOnIdle { assertTrue(pin) }

        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Автопроверка AML").assertIsOff()
        preferences.edit { putBoolean(BIOMETRY_HIDDEN, true) }
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Вход по биометрии").assertDoesNotExist()
        compose.onNodeWithText("Сменить PIN-код").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notificationChannelsAreIndependentAndLinkReceivesCurrentAppId() {
        var profile by mutableStateOf(linked)
        var telegram by mutableStateOf(true)
        var opened = false
        var appId: String? = null

        screen(dark = { true }) {
            NotificationsContent(
                state = ProfileState.Ready(profile),
                appEnabled = true,
                telegramEnabled = telegram,
                onTelegramChange = { telegram = it },
                onBack = {},
                onLink = { appId = it },
                onSystemSettings = { opened = true },
            )
        }

        capture("notifications")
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

    private fun click(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun capture(name: String, dialog: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("captureSettings") != "true") return

        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val bitmap = if (dialog) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        } else {
            compose.onRoot().captureToImage().asAndroidBitmap()
        }
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
