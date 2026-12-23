package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import cash.z.ecc.android.bip39.Mnemonics
import com.profpay.feature.onboarding.presentation.recovery.input.RecoverWalletScreen
import com.profpay.feature.onboarding.presentation.recovery.input.RecoveryPhrase
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RecoverWalletScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val phrase = RecoveryPhrase()
    private var dark by mutableStateOf(false)
    private var checking by mutableStateOf(false)
    private var submissions = 0

    @Test
    fun selectingASuggestionMovesToTheNextCellInBothThemes() {
        repeat(6) { phrase.paste("world") }
        show()

        compose.onNodeWithText("BIP-39").assertIsDisplayed()
        compose.onNodeWithText("w").performClick()
        compose.onNodeWithText("o").performClick()
        compose.onNodeWithContentDescription("Далее").assertIsNotEnabled()
        val bounds = compose
            .onNodeWithText("world")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        capture("light")

        compose.runOnIdle { dark = true }
        assertEquals(bounds, compose.onNodeWithText("world").fetchSemanticsNode().boundsInRoot)
        capture("dark")
        compose.onNodeWithContentDescription("Скрыть слова").performClick()
        compose.onNodeWithText("world").assertDoesNotExist()
        compose.onNodeWithContentDescription("Показать слова").performClick()
        compose.onNodeWithText("r").performClick()
        compose.onNodeWithText("l").performClick()
        compose.onNodeWithText("Одно совпадение").assertIsDisplayed()
        capture("single")

        compose.onNodeWithText("world").performClick()
        cell(8).assertIsSelected()
        val title = compose
            .onNodeWithText("Слово № 8")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals(root.center.x, title.center.x, 1f)
        compose.onNodeWithText("world").assertDoesNotExist()

        cell(7).performClick()
        compose.onNodeWithContentDescription("Далее").assertIsEnabled()
        capture("next")
        compose.onNodeWithContentDescription("Стереть букву").performClick()
        compose.onNodeWithContentDescription("Далее").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Очистить слово").performClick()
        compose.runOnIdle { assertEquals(6, phrase.completed) }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun pagingChangesOnlySuggestionsAndPhysicalKeysEditTheActiveWord() {
        show()
        capture("empty")

        val field = compose.onNodeWithContentDescription("Ввести слово № 1")
        field.assertIsFocused().performKeyInput {
            pressKey(Key.S)
            pressKey(Key.T)
        }

        compose.runOnIdle {
            assertEquals(2, phrase.current.length)
            assertEquals(33, phrase.suggestions.size)
        }

        compose.onNodeWithText("1 / 5").assertIsDisplayed()
        compose.onNodeWithText("Ещё").performClick()
        compose.onNodeWithText("2 / 5").assertIsDisplayed()

        compose.onNodeWithContentDescription("Стереть букву").performClick()
        compose.onNodeWithText("Ещё").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(0, phrase.active)
            assertEquals(0, phrase.completed)
        }
    }

    @Test
    fun pasteRequiresExplicitConfirmationAndCheckingLocksInput() {
        show()
        compose.onNodeWithContentDescription("Вставить из буфера").performClick()
        compose.runOnIdle {
            assertTrue(phrase.ready)
            assertFalse(phrase.keyboardOpen)
            assertEquals(0, submissions)
        }

        compose.onNodeWithText("Продолжить").performScrollTo().performClick()
        compose.onNodeWithText("Проверяем…").assertIsNotEnabled()
        compose.onNodeWithText("Вставить всю фразу").assertIsNotEnabled()
        cell(2).assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, submissions) }
    }

    @Test
    fun compactScreenKeepsKeyboardAndSuggestionsAboveTheNavigationBar() {
        phrase.resize(24)
        phrase.select(23)
        show(Modifier.size(320.dp, 640.dp), bottomPadding = 100f)

        compose.onNodeWithText("w").performClick()
        compose.onNodeWithText("o").performClick()
        compose.onNodeWithText("world").assertIsDisplayed()
        capture("compact")
        val bounds = compose
            .onNodeWithContentDescription("Далее")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(bounds.bottom <= with(compose.density) { 540.dp.toPx() })
        compose.onNodeWithText("world").performClick()
        cell(1).assertIsSelected()

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("BIP-39").assertDoesNotExist()
        compose.onNodeWithText("Вставить всю фразу").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Ввести слово № 1").performScrollTo().performClick()
        compose.onNodeWithText("BIP-39").assertIsDisplayed()
    }

    @Test
    fun lengthSelectorAndBothArrowsKeepPreviouslyEnteredWords() {
        show()
        compose.onNodeWithContentDescription("Количество слов").performScrollTo().performClick()
        compose.onNodeWithText("24 слова").performClick()

        cell(24).performScrollTo().performClick()
        "world".forEach { compose.onNodeWithText(it.toString()).performClick() }

        compose.onNodeWithContentDescription("Предыдущая сота").performClick()
        cell(23).assertIsSelected()
        compose.onNodeWithContentDescription("Следующая сота").performClick()
        cell(24).assertIsSelected()

        compose.onNodeWithText("Далее").performClick()
        cell(1).assertIsSelected()
        compose.runOnIdle { assertEquals(1, phrase.completed) }
    }

    private fun cell(number: Int) = compose.onNodeWithContentDescription("Слово № $number")

    private fun show(modifier: Modifier = Modifier, bottomPadding: Float = 0f) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalBottomPadding provides bottomPadding) {
                    RecoverWalletScreen(
                        phrase = phrase,
                        checking = checking,
                        onPaste = {
                            val code = Mnemonics.MnemonicCode(Mnemonics.WordCount.COUNT_12)
                            try {
                                phrase.paste(code.words.joinToString(" ") { String(it) })
                            } finally {
                                code.clear()
                            }
                        },
                        onBack = {},
                        onSubmit = {
                            submissions++
                            checking = true
                        },
                        modifier = modifier,
                    )
                }
            }
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.mainClock.advanceTimeBy(400)
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "restore-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
