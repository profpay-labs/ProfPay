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
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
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
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.onboarding.presentation.choice.WalletChoiceScreen
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CreateOrRecoverWalletScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private val events = mutableListOf<String>()
    private val create get() = compose.onNodeWithText("Создать", substring = true)
    private val recover get() = compose.onNodeWithText("Восстановить", substring = true)
    private val warning get() = compose.onNodeWithText("Никому не сообщайте seed-фразу")

    @Test
    fun firstLaunchKeepsBothChoicesInPlaceWhenThemeChanges() {
        show()
        compose.onNodeWithContentDescription("Назад").assertDoesNotExist()
        val cards = listOf(create, recover)
        val light = cards.map { it.assertHasClickAction().fetchSemanticsNode().boundsInRoot }
        capture("choice-light")

        compose.runOnIdle { dark = true }
        val graphite = cards.map { it.fetchSemanticsNode().boundsInRoot }
        assertEquals(light, graphite)
        capture("choice-dark")
        assertTrue(events.isEmpty())

        create.performScrollTo().assertIsDisplayed().performClick()
        recover.performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("create", "recover"), events) }
    }

    @Test
    fun addingWalletAllowsReturningWithoutSelectingAnAction() {
        show(onBack = { events += "back" })
        capture("choice-add")
        compose.onNodeWithContentDescription("Назад").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("back"), events) }
    }

    @Test
    fun compactLayoutScrollsAboveTheFloatingBarAndCardEdgesAreClickable() {
        show(modifier = Modifier.size(320.dp, 460.dp), bottomPadding = 100f)

        create.performScrollTo().assertIsDisplayed().performTouchInput { click(percentOffset(0.82f, 0.5f)) }
        val screen = compose.onNodeWithTag("choice")
        screen.performTouchInput { swipeUp(startY = height * 0.7f) }
        warning.assertIsDisplayed()

        val viewport = screen.fetchSemanticsNode().boundsInRoot
        val barTop = viewport.bottom - with(compose.density) { 100.dp.toPx() }
        val warningBottom = warning.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue("Подсказка заканчивается на $warningBottom, панель начинается на $barTop", warningBottom <= barTop)
        capture("choice-scrolled")

        recover.performScrollTo().assertIsDisplayed().performTouchInput { click(percentOffset(0.18f, 0.78f)) }
        compose.runOnIdle { assertEquals(listOf("create", "recover"), events) }
    }

    private fun show(modifier: Modifier = Modifier, bottomPadding: Float = 0f, onBack: (() -> Unit)? = null) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalBottomPadding provides bottomPadding) {
                    WalletChoiceScreen(
                        onCreate = { events += "create" },
                        onRecover = { events += "recover" },
                        onBack = onBack,
                        modifier = modifier.testTag("choice"),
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
