package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.RecipientStatus
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.presentation.model.SendQuote
import com.profpay.feature.transfer.presentation.model.TransferReview
import com.profpay.feature.transfer.presentation.model.TransferUiEvent
import com.profpay.feature.transfer.presentation.send.review.TransferReviewSheet
import com.profpay.feature.transfer.presentation.send.SendForm
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.feature.transfer.presentation.model.TransferErrorMapper
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransferReviewSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val transfer = SendQuote(
        amount = BigDecimal("150"),
        token = TokenType.USDT,
        addressReceiver = "TQ6d2LpNJ5tgWv7UhaYcKBn4MEs9xeAbqR",
        addressSender = "TYzR6w3JxA4EVcLSnQ8fm9keN5DuXjG7W2",
        commission = BigDecimal("6.42"),
        addressWithTokens = null,
        commissionResult = EstimateCommissionResult.EMPTY,
    )
    private val active = RecipientStatus(isContract = false, isActivated = true, activationFee = null)
    private var review by mutableStateOf(TransferReview(transfer, active))
    private var event by mutableStateOf<TransferUiEvent>(TransferUiEvent.Idle)
    private var open by mutableStateOf(true)
    private val confirmed = mutableListOf<TransferReview>()
    private val results = mutableListOf<TransferUiEvent>()
    private val slider get() = compose.onNodeWithContentDescription("Подтвердить перевод")

    @Test
    fun lightReviewAndLoading() = checkTransfer(false)

    @Test
    fun darkReviewAndLoading() = checkTransfer(true)

    private fun checkTransfer(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        render(dark)
        compose.onNodeWithText("Подтверждение перевода").assertIsDisplayed()
        compose.onNodeWithText("≈ 151,80 $").assertExists()
        capture("review-$theme")

        compose.onNodeWithText("Откуда").performClick()
        compose.onNodeWithText(transfer.addressSender).assertExists()
        swipe()

        compose.onNodeWithText("Перевод в обработке").assertIsDisplayed()
        slider.assertDoesNotExist()
        checkBackdrop(dark, "loading-$theme")
        compose.onNode(hasClickAction() and hasText("Детали перевода")).performClick()
        compose.onNodeWithText("≈ 151,80 $").assertExists()
        slider.assertDoesNotExist()
        capture("details-$theme")
        compose.onNodeWithText("Скрыть детали").performClick()
        compose.onNodeWithText("≈ 151,80 $").assertDoesNotExist()

        val result = TransferUiEvent.Success("example")
        compose.runOnIdle { event = result }
        compose.onNodeWithText("Перевод в обработке").assertDoesNotExist()
        compose.onNodeWithText("Перевод выполнен").assertIsDisplayed()
        slider.assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, results.size) }
        checkBackdrop(dark, "success-$theme")

        compose.onNode(hasClickAction() and hasText("Детали перевода")).performClick()
        compose.onNodeWithText(transfer.addressSender).assertExists()
        resultDetail(transfer.addressReceiver).assertExists()
        resultDetail("6,42 TRX").assertExists()
        capture("success-details-$theme")
        compose.onNodeWithText("Готово").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(listOf(review), confirmed)
            assertEquals(listOf(result), results)
        }
    }

    @Test
    fun lightFeeError() = checkFeeError(false)

    @Test
    fun darkFeeError() = checkFeeError(true)

    private fun checkFeeError(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        val feeError = TransferError.InsufficientFeeBalance(transfer.addressSender, "6.420000", "1.5")
        val result = TransferErrorMapper.sendError(feeError)

        render(dark)
        swipe()
        compose.onNodeWithText("Перевод в обработке").assertIsDisplayed()
        compose.runOnIdle { event = result }

        compose.onNodeWithText("Перевод не отправлен").assertIsDisplayed()
        compose.onNodeWithText("Недостаточно TRX на балансе. Для оплаты комиссии нужно 6,42 TRX.").assertIsDisplayed()
        slider.assertDoesNotExist()
        checkBackdrop(dark, "error-$theme")

        compose.onNode(hasClickAction() and hasText("Детали перевода")).performClick()
        compose.onNodeWithText("Адрес для оплаты комиссии").assertExists()
        compose.onNodeWithText("Расчётная комиссия").assertExists()
        compose.onNodeWithText("Вернуться к переводу").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(listOf(result), results)
            assertEquals(listOf(review), confirmed)
        }
    }

    @Test
    fun lightPendingResult() = checkPending(false)

    @Test
    fun darkPendingResult() = checkPending(true)

    private fun checkPending(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        val result = TransferErrorMapper.toPendingEvent(TransferUiResult.Pending("example"))

        render(dark)
        swipe()
        compose.onNode(hasClickAction() and hasText("Детали перевода")).performClick()
        compose.runOnIdle { event = result }

        compose.onNodeWithText("Ждём подтверждения").assertIsDisplayed()
        compose.onNodeWithText("Не отправляйте перевод повторно.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Перевод не отправлен").assertDoesNotExist()
        slider.assertDoesNotExist()
        checkBackdrop(dark, "pending-$theme")

        compose.onNode(hasClickAction() and hasText("Детали перевода")).performClick()
        compose.onNodeWithText(result.message).assertExists()
        compose.runOnIdle { assertEquals(0, results.size) }
        compose.onNodeWithText("Понятно").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(listOf(result), results)
            assertEquals(listOf(review), confirmed)
        }
    }

    @Test
    fun trxSuccessSeparatesReceivedAmountFromDebit() {
        review = TransferReview(
            transfer.copy(token = TokenType.TRX, amount = BigDecimal("18"), commission = BigDecimal("0.27")),
            active.copy(isActivated = false, activationFee = BigDecimal.ONE),
        )
        render(dark = true)
        swipe()
        compose.runOnIdle { event = TransferUiEvent.Success("example") }

        compose.onNodeWithText("16,73 TRX").assertIsDisplayed()
        compose.onNode(hasClickAction() and hasText("Детали перевода")).performClick()
        compose.onNodeWithText("Списано").assertExists()
        resultDetail("18 TRX").assertIsDisplayed()
        resultDetail("1,00 TRX").assertExists()
        resultDetail("0,27 TRX").assertExists()
        capture("trx-details-dark")
    }

    @Test
    fun resultFadesInWhileTheProcessingViewLeaves() {
        render()
        swipe()
        compose.onNodeWithText("Перевод в обработке").assertIsDisplayed()

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnIdle { event = TransferUiEvent.Success("example") }
            compose.mainClock.advanceTimeBy(110)
            compose.onNodeWithText("Перевод в обработке").assertExists()
            compose.onNodeWithText("Перевод выполнен").assertExists()
            slider.assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }

        compose.onNodeWithText("Перевод в обработке").assertDoesNotExist()
        compose.onNodeWithText("Готово").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, results.size) }
    }

    @Test
    fun backIgnoresLoadingAndAcknowledgesAPreviousResultOnlyOnDismiss() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val previous = TransferErrorMapper.previous(TransferOutcome.CONFIRMED, "previous")
        render()
        swipe()

        compose.onNodeWithText("Перевод в обработке").assertIsDisplayed()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Перевод в обработке").assertIsDisplayed()

        compose.runOnIdle { event = previous }
        compose.onNodeWithText("Перевод уже выполнен").assertIsDisplayed()
        compose.onNodeWithText(previous.message).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, results.size) }

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(listOf(previous), results)
            assertEquals(listOf(review), confirmed)
        }
    }

    @Test
    fun incompleteGesturesAndTapsDoNotSend() {
        render()
        slider.assertIsDisplayed().performTouchInput {
            click(center)
            swipe(Offset(centerY, centerY), center)
            swipe(center, centerRight)
            down(Offset(centerY, centerY))
            moveTo(centerRight - Offset(centerY, 0f))
            cancel()
        }
        compose.runOnIdle { assertEquals(0, confirmed.size) }
        compose.onNodeWithContentDescription("Закрыть").performScrollTo().performClick()
        compose.onNodeWithText("Подтверждение перевода").assertDoesNotExist()
    }

    @Test
    fun checksBlockSwipesAndTheContractAlwaysNeedsExplicitConsent() {
        review = TransferReview(transfer)
        render()
        slider.assertIsNotEnabled()
        swipe()
        compose.runOnIdle {
            assertEquals(0, confirmed.size)
            review = TransferReview(transfer, active.copy(isContract = true))
        }

        swipe()
        compose.onNodeWithText("Адрес смарт-контракта").assertIsDisplayed()
        compose.onNodeWithText("Вернуться").performClick()
        compose.runOnIdle { assertEquals(0, confirmed.size) }
        swipe()
        compose.onNodeWithText("Продолжить").performClick()
        compose.onNodeWithText("Перевод в обработке").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(review), confirmed) }
    }

    @Test
    fun activationAndErrorKeepTheirOwnStates() {
        review = TransferReview(
            transfer.copy(token = TokenType.TRX, amount = BigDecimal("18"), commission = BigDecimal("0.27")),
            active.copy(isActivated = false, activationFee = BigDecimal.ONE),
        )

        render(dark = true)
        compose.onNodeWithText("Активация адреса").assertExists()
        compose.onNodeWithText("16,73 TRX").assertIsDisplayed()
        compose.onNodeWithText("К списанию").assertIsDisplayed()
        capture("activation-dark")

        swipe()
        val failure = TransferUiEvent.Error("Ошибка перевода", "Проверьте реквизиты")
        compose.runOnIdle { event = failure }

        slider.assertDoesNotExist()
        compose.onNodeWithText("Проверьте реквизиты").assertIsDisplayed()

        compose.onNodeWithText("Вернуться к переводу").performClick()
        compose.runOnIdle { assertEquals(listOf(failure), results) }
    }

    @Test
    fun largeAmountKeepsEveryDecimalAndCannotBeSentWithZeroNetValue() {
        review = TransferReview(transfer.copy(amount = BigDecimal("123456789.123456")), active)
        render()

        val layouts = mutableListOf<TextLayoutResult>()
        compose
            .onNodeWithText("123\u00a0456\u00a0789,123456", useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        val amount = layouts.single()
        assertTrue("Сумма перевода обрезана", !amount.hasVisualOverflow)
        assertEquals("Сумма должна помещаться в строку при стандартном масштабе", 1, amount.lineCount)
        capture("large-light")

        compose.runOnIdle {
            review = TransferReview(transfer.copy(token = TokenType.TRX, amount = transfer.commission), active)
        }
        slider.assertIsNotEnabled()
        swipe()
        compose.runOnIdle { assertEquals(0, confirmed.size) }
    }

    @Test
    fun accessibleActionRequestsConfirmationBeforeSending() {
        render()
        slider.assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Подтвердить перевод?").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, confirmed.size) }
        compose.onNodeWithText("Подтвердить").performClick()
        compose.runOnIdle { assertEquals(listOf(review), confirmed) }
    }

    private fun resultDetail(value: String) =
        compose.onNode(hasText(value) and hasAnySibling(hasText("Откуда")))

    private fun swipe() {
        slider.assertIsDisplayed().performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }
    }

    private fun render(dark: Boolean = false) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val model = review.transfer
                val rate = BigDecimal("0.28")
                SendForm(
                    token = model.token,
                    balance = if (model.token == TokenType.TRX) BigDecimal("24") else BigDecimal("200"),
                    address = model.addressReceiver,
                    amount = model.amount.toPlainString(),
                    rate = rate,
                    invalidAddress = false,
                    warning = null,
                    estimating = false,
                    commission = model.commission,
                    onAddressChange = {},
                    onAmountChange = {},
                    onContinue = { open = true },
                    onBack = {},
                    modifier = if (open) Modifier.blur(2.5.dp) else Modifier,
                    bottomPadding = 96.dp,
                )
                if (open) {
                    TransferReviewSheet(
                        review = review,
                        rate = rate,
                        event = event,
                        onDismiss = { open = false },
                        onConfirm = {
                            confirmed += it
                            event = TransferUiEvent.Loading
                        },
                        onResult = {
                            results += it
                            open = false
                        },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun checkBackdrop(dark: Boolean, name: String) {
        // Снимаем саму панель после отрисовки кадра, а не предыдущую высоту системного окна.
        val panel = compose.onNodeWithTag("transfer-sheet").captureToImage().toPixelMap()
        capture(name)

        val minContrast = if (dark) 0.07f else 0.31f
        val y = (panel.height * 0.15f).toInt()

        // По обе стороны от сот должен быть цвет темы, а не серая подложка формы.
        for (part in listOf(0.12f, 0.88f)) {
            val x = (panel.width * part).toInt()
            val pixel = panel[x, y]
            val accent = if (dark) pixel.green else pixel.blue

            assertTrue("$name: unexpected background at $x, $y: $pixel", accent - pixel.red > minContrast)
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.waitForIdle()
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        image.recycle()
    }
}
