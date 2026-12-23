package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import android.graphics.Bitmap
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.onboarding.presentation.components.SecureSeedWindow
import com.profpay.feature.onboarding.presentation.seed.SeedConfirmationScreen
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SeedConfirmationScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private var words by mutableStateOf(List(12) { "demo" + (it + 1).toString().padStart(2, '0') })
    private val events = mutableListOf<String>()
    private val check get() = compose.onNodeWithText("Проверить")

    @Test
    fun selectionSurvivesThemeChangesAndOnlyCorrectAnswersCanProceed() {
        show()
        val numbers = positions()
        assertEquals(4, numbers.size)
        check.assertIsNotEnabled()
        cell(numbers.first()).assertIsSelected()
        capture("empty-light")

        choose(numbers[0])
        cell(numbers[1]).assertIsSelected()
        compose.onNodeWithText("1 из 4").assertExists()
        val bounds = numbers.map { cell(it).fetchSemanticsNode().boundsInRoot }
        capture("cells-light")

        compose.runOnIdle { dark = true }
        assertEquals(bounds, numbers.map { cell(it).fetchSemanticsNode().boundsInRoot })
        cell(numbers[1]).assertIsSelected()
        capture("cells-dark")

        choose(if (numbers[1] == 4) 5 else 4)
        choose(numbers[2])
        check.assertIsNotEnabled()
        choose(numbers[3])
        check.assertIsEnabled().performScrollTo().performClick()
        compose.onNodeWithText("Фраза не совпала.", substring = true).assertIsDisplayed()
        check.assertIsDisplayed()
        compose.runOnIdle { assertTrue(events.isEmpty()) }
        capture("mismatch-dark")

        cell(numbers[1]).performScrollTo().performClick()
        choose(numbers[1])
        compose.onNodeWithText("Фраза не совпала.", substring = true).assertDoesNotExist()
        compose.onNodeWithText("4 из 4").assertExists()
        check.performScrollTo().performClick()
        check.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(listOf("next"), events) }
    }

    @Test
    fun replacingWalletClearsAnswersAndBackDoesNotConfirm() {
        show()
        choose(positions().first())
        compose.runOnIdle { words = words.map { "new" + it } }
        compose.onNodeWithText("0 из 4").assertExists()
        check.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Назад").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("back"), events) }
    }

    @Test
    fun compactScreenKeepsAllQuestionsAndTheActionReachable() {
        show(Modifier.size(320.dp, 460.dp), bottomPadding = 100f)

        val numbers = positions()
        cell(numbers.last()).performScrollTo().performClick()
        choose(numbers.last())
        numbers.take(3).forEach(::choose)
        check.performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("next"), events) }
    }

    @Test
    fun longOptionsFitOnNarrowScreens() {
        words = List(12) { "mmmmmm" + (it + 1).toString().padStart(2, '0') }
        show(Modifier.size(320.dp, 680.dp))

        positions().forEach { position ->
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(words[position - 1], useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertFalse(layouts.single().hasVisualOverflow)
            choose(position)
        }
        check.performScrollTo().assertIsEnabled()
        capture("long-words")
    }

    @Test
    fun protectionLastsThroughoutOverlappingSteps() {
        var record by mutableStateOf(true)
        var verify by mutableStateOf(false)
        compose.setContent {
            if (record) SecureSeedWindow()
            if (verify) SecureSeedWindow()
        }

        compose.runOnIdle {
            assertTrue(secure())
            verify = true
        }
        compose.runOnIdle { record = false }
        compose.runOnIdle {
            assertTrue(secure())
            verify = false
        }
        compose.runOnIdle { assertFalse(secure()) }
    }

    @Test
    fun preExistingProtectionSurvivesLeavingTheScreen() {
        var verify by mutableStateOf(true)
        compose.runOnIdle { compose.activity.window.addFlags(FLAG_SECURE) }
        compose.setContent { if (verify) SecureSeedWindow() }

        compose.runOnIdle { verify = false }
        compose.runOnIdle { assertTrue(secure()) }
    }

    private fun secure() = compose.activity.window.attributes.flags and FLAG_SECURE != 0

    private fun positions() = compose.onAllNodes(hasContentDescription("Слово № ", substring = true))
        .fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.ContentDescription].single().substringAfterLast(' ').toInt() }
        .sorted()

    private fun cell(position: Int) = compose.onNodeWithContentDescription("Слово № $position")

    private fun choose(position: Int) {
        compose.onNodeWithText(words[position - 1]).performScrollTo().performClick()
    }

    private fun show(modifier: Modifier = Modifier, bottomPadding: Float = 0f) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalBottomPadding provides bottomPadding) {
                    SeedConfirmationScreen(
                        words = words,
                        goToBack = { events += "back" },
                        goToWalletAdded = { events += "next" },
                        modifier = modifier,
                    )
                }
            }
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
