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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.onboarding.presentation.seed.CreateWalletSeedScreen
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CreateNewWalletScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private val events = mutableListOf<String>()
    private var words by mutableStateOf(List(12) { "demo" + (it + 1).toString().padStart(2, '0') })
    private val reveal get() = compose.onNodeWithText("Показать слова")
    private val next get() = compose.onNodeWithText("Я записал фразу")
    private val copy get() = compose.onNodeWithText("Копировать")

    @Test
    fun wordsAndCopyOnlyExistWhileOpenInBothThemes() {
        show()
        assertLocked()
        capture("safe-light")

        val locked = reveal.fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { dark = true }
        assertEquals(locked, reveal.fetchSemanticsNode().boundsInRoot)
        capture("safe-dark")

        reveal.performScrollTo().performClick()
        val darkBounds = words.indices.map { word(it).fetchSemanticsNode().boundsInRoot }
        capture("words-dark")
        compose.runOnIdle { dark = false }
        assertEquals(darkBounds, words.indices.map { word(it).fetchSemanticsNode().boundsInRoot })
        capture("words-light")

        copy.performScrollTo().performClick()
        compose.onNodeWithText("Скрыть").performClick()
        assertLocked()
        compose.onNodeWithContentDescription("Назад").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("copy", "back"), events) }
    }

    @Test
    fun closingSafetyGuideDoesNotSkipConfirmation() {
        show()
        reveal.performScrollTo().performClick()
        next.performScrollTo().performClick()
        words.indices.forEach { word(it).assertDoesNotExist() }
        capture("guide-light", sheet = true)
        compose.onNodeWithContentDescription("Закрыть памятку").performClick()
        word(0).assertExists()
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        compose.runOnIdle { dark = true }
        next.performScrollTo().performClick()
        capture("guide-dark", sheet = true)
        compose.onNodeWithText("Перейти к проверке").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("verify"), events) }
    }

    @Test
    fun readingGuideInAdvanceStillRequiresRevealingTheWords() {
        show()
        compose.onNodeWithText("Как хранить seed-фразу").performScrollTo().performClick()
        compose.onNodeWithText("Понятно").performScrollTo().performClick()
        assertLocked()

        reveal.performScrollTo().performClick()
        next.performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("verify"), events) }
    }

    @Test
    fun leavingTheAppLocksTheSafe() {
        show()
        reveal.performScrollTo().performClick()
        word(0).assertExists()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        assertLocked()
    }

    @Test
    fun replacingWalletWhileReadingGuideDoesNotRevealTheReplacement() {
        show()
        reveal.performScrollTo().performClick()
        next.performScrollTo().performClick()
        compose.onNodeWithText("Перейти к проверке").assertExists()

        compose.runOnIdle { words = words.reversed() }

        assertLocked()
        compose.onNodeWithText("Перейти к проверке").assertDoesNotExist()
        compose.runOnIdle { assertTrue(events.isEmpty()) }
    }

    @Test
    fun compactScreenKeepsLastWordAndActionsReachableAboveNavigation() {
        show(Modifier.size(320.dp, 460.dp), bottomPadding = 100f)
        reveal.performScrollTo().performClick()
        word(11).performScrollTo().assertIsDisplayed()

        val screen = compose.onNodeWithTag("seed-screen")
        screen.performTouchInput { swipeUp(startY = height * 0.72f) }
        val bar = screen.fetchSemanticsNode().boundsInRoot.bottom - with(compose.density) { 100.dp.toPx() }
        next.assertIsDisplayed()
        assertTrue(next.fetchSemanticsNode().boundsInRoot.bottom <= bar)
        capture("seed-compact")
    }

    private fun word(index: Int) = compose.onNodeWithContentDescription("${index + 1}. ${words[index]}")

    private fun assertLocked() {
        reveal.assertExists()
        next.assertIsNotEnabled()
        copy.assertDoesNotExist()
        words.indices.forEach { word(it).assertDoesNotExist() }
    }

    private fun show(modifier: Modifier = Modifier, bottomPadding: Float = 0f) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalBottomPadding provides bottomPadding) {
                    CreateWalletSeedScreen(
                        words = words,
                        goToBack = { events += "back" },
                        goToSeedPhraseConfirmation = { events += "verify" },
                        onCopy = { events += "copy" },
                        modifier = modifier.testTag("seed-screen"),
                    )
                }
            }
        }
    }

    private fun capture(name: String, sheet: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val bitmap = if (sheet) {
            // ModalBottomSheet живёт в отдельном окне, снимок Activity его не захватывает.
            compose.onNodeWithContentDescription("Закрыть памятку").assertIsDisplayed()
            compose.waitForIdle()
            checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        } else {
            compose.onRoot().captureToImage().asAndroidBitmap()
        }
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
