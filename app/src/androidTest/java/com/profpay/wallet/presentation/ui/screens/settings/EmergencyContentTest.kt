package com.profpay.wallet.presentation.ui.screens.settings

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.settings.presentation.security.emergency.EmergencyAction
import com.profpay.feature.settings.presentation.security.emergency.EmergencyContent
import com.profpay.feature.settings.presentation.security.emergency.EmergencyMode
import com.profpay.feature.settings.presentation.security.emergency.EmergencyStep
import com.profpay.feature.settings.presentation.security.emergency.EmergencyUiState
import com.profpay.wallet.presentation.navigation.settingsFrame
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EmergencyContentTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf(EmergencyUiState(mode = EmergencyMode.Unconfigured))
    private val actions = mutableListOf<EmergencyAction>()
    private var backs = 0

    @Test
    fun switchingThePreviewNeverChangesAccess() {
        render()
        compose.onNodeWithText("Второй PIN").assertIsSelected()
        compose.onNodeWithText("Второй профиль").assertIsDisplayed()
        capture("two-light")

        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText("Основной PIN").performClick()
            compose.mainClock.advanceTimeBy(80)
            compose.onNodeWithText("Второй профиль").assertExists()
            compose.onNodeWithText("Основной профиль").assertExists()
        } finally {
            compose.mainClock.autoAdvance = true
        }

        compose.onNodeWithText("Основной PIN").assertIsSelected()
        compose.onNodeWithText("Второй профиль").assertDoesNotExist()
        capture("two-primary")

        compose.onNodeWithContentDescription("Как работает экстренный доступ").performClick()
        compose.onNodeWithText("Это настоящий кошелёк").assertExists()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle { assertTrue(actions.isEmpty()) }

        click("Настроить второй PIN")
        assertSecondPinChanges()
        click("Продолжить")
        compose.runOnIdle { assertEquals(listOf(EmergencyAction.Setup), actions) }
    }

    @Test
    fun creationAndReactivationExplainTheNextStep() {
        state = EmergencyUiState(mode = EmergencyMode.NeedsWallet)
        render(dark = true)

        compose.onNodeWithText("Проверить резервные копии").assertDoesNotExist()
        click("Как создать второй кошелёк")
        compose.onNodeWithText("Сохраните новую seed-фразу.", substring = true).assertExists()
        click("Понятно")
        compose.runOnIdle {
            assertTrue(actions.isEmpty())
            state = EmergencyUiState(mode = EmergencyMode.Paused)
        }

        click("Вернуть второй вход")
        assertSecondPinChanges()
        compose.onNodeWithText("Подтвердите основной PIN и введите прежний", substring = true).assertExists()
        click("Продолжить")
        compose.runOnIdle { assertEquals(listOf(EmergencyAction.Setup), actions) }
    }

    @Test
    fun verificationAndArmingAreSeparateActions() {
        state = EmergencyUiState(mode = EmergencyMode.Ready)
        render(dark = true)
        capture("two-dark")

        click("Как работают два PIN")
        assertSecondPinChanges()
        click("Понятно")

        click("Проверить резервные копии")
        compose.onNodeWithText("Включить удаление").assertDoesNotExist()
        click("Начать проверку")
        compose.runOnIdle {
            assertEquals(listOf(EmergencyAction.Verify), actions)
            state = state.copy(step = EmergencyStep.Reserve)
        }

        click("Выбрать файл")
        compose.runOnIdle {
            assertEquals(EmergencyAction.PickFile, actions.last())
            state = state.copy(step = EmergencyStep.Confirm)
        }

        compose.onNodeWithText("Ключи и кошельки второго профиля останутся", substring = true).assertExists()
        click("Оставить только скрытие")
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(2, actions.size)
            state = state.copy(step = EmergencyStep.Confirm)
        }

        click("Включить удаление")
        compose.runOnIdle { assertEquals(EmergencyAction.ConfirmRemoval, actions.last()) }
    }

    @Test
    fun armedModeWarnsAndSeparatesDisarmFromDisable() {
        state = EmergencyUiState(mode = EmergencyMode.Armed)
        render()

        compose.onNodeWithText("Удаление включено").assertIsDisplayed()
        compose.onNodeWithText("Второй профиль и его ключи сохранятся.").assertIsDisplayed()
        capture("two-armed")
        click("Удаление включено")
        compose.onNodeWithText("Что останется").assertExists()
        click("Отмена")
        compose.runOnIdle { assertTrue(actions.isEmpty()) }

        click("Отключить удаление")
        click("Подтвердить основным PIN")
        click("Отключить второй вход")
        click("Подтвердить основным PIN")
        compose.runOnIdle { assertEquals(listOf(EmergencyAction.Disarm, EmergencyAction.Disable), actions) }
    }

    @Test
    fun unknownStateNeverClaimsThatRemovalIsOff() {
        state = EmergencyUiState(message = "Ошибка чтения")
        render()

        compose.onNodeWithText("Ошибка чтения").assertExists()
        compose.onNodeWithText("Настроить второй PIN").assertDoesNotExist()
        click("Повторить")
        compose.runOnIdle {
            assertEquals(listOf(EmergencyAction.Retry), actions)
            state = EmergencyUiState(mode = EmergencyMode.Ready, busy = true)
        }

        compose.onNodeWithText("Проверить резервные копии").assertIsNotEnabled()
    }

    private fun assertSecondPinChanges() {
        for (text in listOf("Вход только по PIN", "Уведомления без подробностей", "AML только вручную", "Активация адресов")) {
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }
    }

    private fun render(dark: Boolean = false) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                EmergencyContent(
                    state = state,
                    frame = settingsFrame(),
                    onBack = {
                        backs++
                        state = state.copy(step = EmergencyStep.Overview)
                    },
                    onAction = { actions.add(it) },
                )
            }
        }
    }

    private fun click(label: String) {
        compose.onNodeWithText(label).performScrollTo().performClick()
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureSettings") != "true") return

        val frame = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
