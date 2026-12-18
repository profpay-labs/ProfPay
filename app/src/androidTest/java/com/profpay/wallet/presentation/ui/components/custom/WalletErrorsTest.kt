package com.profpay.wallet.presentation.ui.components.custom

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.wallet.presentation.ui.connection.ConnectionHost
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryPhrase
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.aml.AmlSection
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.RecoveryConfirmation
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.RecoveryContent
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlFeeState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class WalletErrorsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)

    @Test
    fun recoveryErrorKeepsItsActionAcrossThemes() {
        var returns = 0
        val failure = WalletCreationState.Failed(
            "Не удалось восстановить кошелёк",
            "Вернитесь к вводу сид-фразы и проверьте порядок слов.",
        )

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                RecoveryConfirmation(
                    local = true,
                    addresses = (0..6).associateWith { "Адрес ${it + 1}" },
                    state = failure,
                    onBack = { returns++ },
                    onConfirm = { error("Повторное восстановление") },
                )
            }
        }

        val action = compose.onNodeWithText("Вернуться к вводу")
        action.performScrollTo().assertIsDisplayed()
        capture("prism-light")
        compose.runOnIdle { dark = true }
        action.assertIsDisplayed()
        capture("prism-dark")

        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle { assertEquals(1, returns) }
    }

    @Test
    fun correctionKeepsTheActiveCellAndInput() {
        val phrase = RecoveryPhrase().apply {
            select(6)
            append('z')
            append('z')
            keyboardOpen = false
        }

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                RecoveryContent(phrase, false, {}, {}, { error("Отправка неверной фразы") })
            }
        }

        val action = compose.onNodeWithText("Исправить слово")
        action.performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Проверьте слово № 7").assertIsDisplayed()
        capture("signal-light")
        compose.runOnIdle { dark = true }
        action.assertIsDisplayed()
        capture("signal-dark")
        action.performClick()

        compose.onNodeWithText("Исправить слово").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(6, phrase.active)
            assertEquals(2, phrase.current.length)
            assertTrue(phrase.keyboardOpen)
        }
    }

    @Test
    fun partialTransferRequiresExplicitAcknowledgement() {
        var acknowledgements = 0
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                PrismError(
                    title = "Перевод выполнен частично",
                    message = "Списана только комиссия.",
                    actionLabel = "Понятно",
                    onAction = { acknowledgements++ },
                    onDismiss = null,
                )
            }
        }

        compose.onNodeWithContentDescription("Закрыть").assertDoesNotExist()
        pressBack()
        compose.onNodeWithText("Понятно").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, acknowledgements) }
    }

    @Test
    fun criticalErrorTakesPriorityAndDuplicateSignalRunsOnce() {
        lateinit var messages: WalletMessages
        var checks = 0
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                WithWalletMessages { messages = it }
            }
        }

        compose.runOnIdle {
            messages.critical("Не удалось сохранить", "Попробуйте позже.")
            repeat(2) {
                messages.signal(
                    "Нет интернета", "Проверьте подключение.",
                    action = SignalAction("Проверить связь", { checks++ }, retry = true),
                )
            }
        }

        compose.onNodeWithText("Проверить связь").assertDoesNotExist()
        compose.onNodeWithText("Понятно").performClick()
        compose.onNodeWithText("Проверить связь").assertIsDisplayed().performClick()
        compose.onNodeWithText("Проверить связь").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, checks) }
    }

    @Test
    fun swipingSignalDoesNotRunItsAction() {
        lateinit var messages: WalletMessages
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, true) {
                WithWalletMessages { messages = it }
            }
        }

        compose.runOnIdle {
            messages.signal(
                "Нет интернета", "Проверьте подключение.",
                action = SignalAction("Проверить связь", { error("Запрос при закрытии") }),
            )
        }
        compose.onNodeWithText("Нет интернета").performTouchInput {
            swipeLeft(startX = centerX, endX = centerX - width * 2f)
        }
        compose.onNodeWithText("Проверить связь").assertDoesNotExist()
    }

    @Test
    fun amlRetryOnlyRequestsTheReport() {
        var requests = 0
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, true) {
                AmlSection(
                    state = AmlUiState.Error("Сервис временно недоступен."),
                    walletName = null,
                    fee = AmlFeeState.Unavailable,
                    paying = false,
                    downloading = false,
                    onRefresh = { requests++ },
                    onRetryFee = { error("Запрос стоимости") },
                    onPay = { error("Повторное списание") },
                    onPdf = { error("Загрузка PDF") },
                )
            }
        }

        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.onNodeWithText("Отчёт AML недоступен").assertDoesNotExist()
        compose.onNodeWithText("Повторить запрос").performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test
    fun checkingConnectionDoesNotRepeatImport() {
        var state by mutableStateOf(ConnectionState(internet = false))
        var checks = 0
        var imports = 0
        val reason = "Для проверки адресов нужна сеть."

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(state, onRetry = { checks++ }) {
                    RecoveryConfirmation(
                        local = false,
                        addresses = (0..6).associateWith { "Адрес ${it + 1}" },
                        state = WalletCreationState.Ready,
                        onBack = {},
                        onConfirm = { imports++ },
                    )
                }
            }
        }

        val slider = compose.onNodeWithContentDescription("Добавить кошелёк")
        slider.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText(reason).assertIsDisplayed()
        val signal = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion) and hasAnyDescendant(hasText(reason)),
        )
        val bounds = signal.fetchSemanticsNode().boundsInRoot
        val address = compose.onNodeWithContentDescription("Сверить адреса кошелька")
        assertTrue(address.fetchSemanticsNode().boundsInRoot.bottom <= bounds.top)
        assertTrue(bounds.bottom <= slider.fetchSemanticsNode().boundsInRoot.top)
        capture("offline-light")
        compose.runOnIdle { dark = true }
        capture("offline-dark")
        compose.onNodeWithText("Проверить связь").performClick()
        compose.runOnIdle { state = ConnectionState() }
        compose.onNodeWithText(reason).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, checks)
            assertEquals(0, imports)
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()

        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        // Системное окно Dialog использует собственные часы анимации.
        automation.waitForIdle(400, 4_000)
        val image = automation.takeScreenshot()
        File(compose.activity.cacheDir, "errors-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
