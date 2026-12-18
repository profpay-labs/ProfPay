package com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.feature.smartList.SmartOverviewContent
import com.profpay.wallet.presentation.ui.navigation.BottomBarTab
import com.profpay.wallet.presentation.ui.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.smartcontract.ContractOverview
import com.profpay.wallet.presentation.viewmodel.smartcontract.EstimateResourcePriceResult
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CreateContractSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var quote by mutableStateOf(EstimateResourcePriceResult(99_603_575))
    private var dark by mutableStateOf(false)
    private var open by mutableStateOf(true)
    private val submissions = mutableListOf<BigDecimal>()
    private var retries = 0

    private val slider get() = compose.onNodeWithContentDescription("Подтвердить создание контракта")
    private val more get() = compose.onNodeWithText("За что комиссия?")

    @Test
    fun bothThemesKeepTheAmountAndResourceBreakdownInPlace() {
        render()
        val amount = compose.onNodeWithText("99,603575 TRX")

        fun bounds() = listOf(amount, more, slider).map { it.fetchSemanticsNode().boundsInRoot }
        val initial = bounds()
        capture("light")
        compose.runOnIdle { dark = true }
        assertEquals(initial, bounds())
        capture("dark")

        more.performScrollTo().performClick()
        compose.onNodeWithText("Energy").assertIsDisplayed()
        compose.onNodeWithText("Bandwidth").performScrollTo().assertIsDisplayed()
        slider.assertIsDisplayed()
        capture("details-dark")
        compose.runOnIdle { dark = false }
        capture("details-light")

        more.performScrollTo().performClick()
        compose.onNodeWithText("Energy").assertDoesNotExist()
        compose.onNodeWithContentDescription("Закрыть").performScrollTo().performClick()
        slider.assertDoesNotExist()
        assertEquals(emptyList<BigDecimal>(), submissions)
    }

    @Test
    fun noConfirmationUntilANewValidQuoteIsAvailable() {
        quote = EstimateResourcePriceResult(commission = 99_603_575, isLoading = true)
        render()
        compose.onNodeWithText("Рассчитываем…").assertIsDisplayed()
        compose.onNodeWithText("99,603575 TRX").assertDoesNotExist()
        slider.assertIsNotEnabled()
        capture("loading")
        swipe()

        compose.runOnIdle { quote = EstimateResourcePriceResult(0) }
        slider.assertIsNotEnabled()
        capture("error")
        compose.onNodeWithText("Повторить расчёт").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, retries)
            assertEquals(emptyList<BigDecimal>(), submissions)
            quote = EstimateResourcePriceResult(1)
        }
        compose.onNodeWithText("0,000001 TRX").assertIsDisplayed()
        slider.assertIsEnabled()
        swipe()
        slider.assertDoesNotExist()
        assertEquals(listOf(BigDecimal("0.000001")), submissions)
    }

    @Test
    fun tapsAndPartialDragsCancelThenACompleteSwipeSubmitsOnce() {
        render()
        slider.performTouchInput {
            click()
            swipe(center, centerRight)
            down(Offset(centerY, centerY))
            moveTo(center)
        }
        capture("drag")

        compose.mainClock.autoAdvance = false
        try {
            slider.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(80)
            capture("return")
        } finally {
            compose.mainClock.autoAdvance = true
        }

        compose.waitForIdle()
        assertEquals(emptyList<BigDecimal>(), submissions)

        swipe()
        slider.assertDoesNotExist()
        assertEquals(listOf(BigDecimal("99.603575")), submissions)
    }

    @Test
    fun changingPriceDuringDragRequiresANewGesture() {
        render()
        slider.performTouchInput {
            down(Offset(centerY, centerY))
            moveTo(center)
        }
        compose.runOnIdle { quote = EstimateResourcePriceResult(200_000_000) }
        slider.performTouchInput {
            moveTo(centerRight - Offset(centerY, 0f))
            up()
        }
        compose.onNodeWithText("200 TRX").assertIsDisplayed()
        assertEquals(emptyList<BigDecimal>(), submissions)
    }

    @Test
    fun accessibleConfirmationShowsTheFeeAndSupportsCancellation() {
        render()
        slider.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Комиссия за создание в сети TRON — 99,603575 TRX.").assertIsDisplayed()
        compose.onNodeWithText("Отмена").performClick()
        compose.runOnIdle { assertEquals(emptyList<BigDecimal>(), submissions) }

        slider.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Создать").performClick()
        slider.assertDoesNotExist()
        assertEquals(listOf(BigDecimal("99.603575")), submissions)
    }

    private fun swipe() {
        slider.performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }
    }

    private fun render() {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.SmartContracts) {} }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        SmartOverviewContent(
                            overview = ContractOverview(walletName = "Кошелёк 1", activated = true),
                            cards = emptyList(),
                            onCreate = { open = true },
                            onReissue = {},
                            onOpenBot = {},
                            onCopy = {},
                            onExplorer = {},
                            onDealAction = { _, _ -> },
                            modifier = if (open) Modifier.blur(2.5.dp) else Modifier,
                        )
                    }
                }
                if (open) {
                    CreateContractSheet(
                        quote = quote,
                        onRetry = { retries++ },
                        onDismiss = { open = false },
                        onConfirm = { submissions += it },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.waitForIdle()
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(compose.activity.cacheDir, "create-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        image.recycle()
    }
}
