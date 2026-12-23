package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.onboarding.presentation.create.WalletCreationScreen
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WalletCreationScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private var phase by mutableStateOf<WalletCreationState>(WalletCreationState.Ready)
    private var creates = 0
    private val slider get() = compose.onNodeWithContentDescription("Создать кошелёк")

    @Test
    fun onlyACompleteSwipeStartsSavingAndSuccessHidesTheControl() {
        show()
        compose.onNodeWithText("Seed-фраза проверена").assertIsDisplayed()
        val bounds = slider.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        capture("ready-light")

        slider.performTouchInput {
            click()
            swipe(Offset(centerY, centerY), center)
            swipe(center, centerRight)
        }

        compose.runOnIdle {
            assertEquals(0, creates)
            dark = true
        }

        assertEquals(bounds, slider.fetchSemanticsNode().boundsInRoot)
        capture("ready-dark")
        confirm()
        compose.onNodeWithText("Создаём кошелёк").assertIsDisplayed()
        slider.assertDoesNotExist()
        capture("saving-dark")

        compose.runOnIdle { phase = WalletCreationState.Saved(needsSelection = false) }
        compose.onNodeWithText("Кошелёк создан").assertIsDisplayed()
        slider.assertDoesNotExist()
        capture("saved-dark")
        compose.runOnIdle { assertEquals(1, creates) }
    }

    @Test
    fun networkErrorRequiresAnExplicitRetry() {
        show()
        val brand = compose.onNodeWithText("ProfPay")
        val brandPosition = brand.fetchSemanticsNode().boundsInRoot

        slider.performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(1, creates) }
        compose.onNodeWithText("Сохраняем…").assertIsDisplayed()

        compose.runOnIdle {
            phase = WalletCreationState.Failed("Нет связи", "Проверьте подключение к интернету и повторите попытку.")
        }
        compose.onNodeWithText("Нет связи").assertIsDisplayed()
        val message = compose.onNodeWithText("Проверьте подключение", substring = true)
        message.assertIsDisplayed()
        val node = message.fetchSemanticsNode()
        assertEquals(node.size.height.toFloat(), node.boundsInRoot.height, 1f)
        assertTrue(node.boundsInRoot.bottom < slider.fetchSemanticsNode().boundsInRoot.top)
        assertEquals(brandPosition, brand.fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("Сдвиньте ещё раз").assertIsDisplayed()
        capture("offline-light")
        compose.runOnIdle { assertEquals(1, creates) }

        confirm()
        slider.assertDoesNotExist()
        compose.runOnIdle { assertEquals(2, creates) }
    }

    @Test
    fun compactScreenKeepsTheSliderAboveFloatingNavigation() {
        show(Modifier.size(320.dp, 460.dp), bottomPadding = 100f)

        slider.assertIsDisplayed()
        val bottom = slider.fetchSemanticsNode().boundsInRoot.bottom
        val limit = with(compose.density) { (460.dp - 100.dp).toPx() }
        assertTrue("Нижняя граница ползунка $bottom, начало панели $limit", bottom <= limit)
        confirm()

        compose.runOnIdle { assertEquals(1, creates) }
    }

    private fun confirm() {
        slider.performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }
    }

    private fun show(modifier: Modifier = Modifier, bottomPadding: Float = 0f) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalBottomPadding provides bottomPadding) {
                    WalletCreationScreen(
                        state = phase,
                        onCreate = {
                            creates++
                            phase = WalletCreationState.Saving
                        },
                        modifier = modifier,
                    )
                }
            }
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "creation-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
