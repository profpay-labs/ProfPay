package com.profpay.wallet.presentation.ui.feature.wallet.send

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.presentation.send.SendForm
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SendFormTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var amount by mutableStateOf("")
    private var address by mutableStateOf("")
    private var balance by mutableStateOf(BigDecimal("2.000003"))
    private var fee by mutableStateOf<BigDecimal?>(null)
    private var estimating by mutableStateOf(false)
    private var invalid by mutableStateOf(false)
    private var warning by mutableStateOf<String?>(null)
    private var back = 0

    @Test
    fun presetsUseAvailableTrxAndReplaceManualEntry() {
        open()

        compose.onNodeWithText("До вычета комиссии").assertExists()
        compose.onNodeWithContentDescription("Сумма перевода").performTextReplacement("0,12")
        for ((label, value) in listOf("25%" to "0.5", "50%" to "1.000001", "75%" to "1.500002", "Макс." to "2.000003")) {
            compose.onNodeWithText(label).performScrollTo().performClick().assertIsSelected()
            compose.runOnIdle { assertEquals(value, amount) }
        }

        compose.onNodeWithText("≈ 0,56 $").assertExists()
        compose.onNodeWithContentDescription("Сумма перевода").performTextReplacement("1,23")
        compose.onNodeWithText("Макс.").assertIsNotSelected()
        compose.onNodeWithText("1,23 TRX").assertExists()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.runOnIdle { assertEquals(1, back) }
    }

    @Test
    fun zeroAndSubSunSharesAreDisabledAndEqualSharesHaveOneSelection() {
        balance = BigDecimal.ZERO
        open()
        compose.onNodeWithText("Макс.").assertIsNotEnabled()

        compose.runOnIdle { balance = BigDecimal("0.000001") }
        compose.onNodeWithText("75%").assertIsNotEnabled()
        compose.onNodeWithText("Макс.").performClick()
        compose.runOnIdle {
            assertEquals("0.000001", amount)
            balance = BigDecimal("0.000002")
        }

        compose.onNodeWithText("25%").assertIsNotEnabled()
        compose.onNodeWithText("75%").performClick().assertIsSelected()
        compose.onNodeWithText("50%").assertIsNotSelected()
        compose.onNodeWithText("50%").performClick().assertIsSelected()
        compose.onNodeWithText("75%").assertIsNotSelected()
    }

    @Test
    fun recipientAndCommissionMustBeReadyBeforeReview() {
        open()
        val next = compose.onNodeWithText("Далее")
        next.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Вставить адрес").assertExists()
        compose.onNodeWithText("50%").performClick()

        compose.runOnIdle { invalid = true }
        compose.onNodeWithContentDescription("Адрес получателя").performTextReplacement("test")
        compose.onNodeWithText("Проверьте адрес TRON").assertExists()
        next.assertIsNotEnabled()

        compose.runOnIdle {
            address = "TExampleRecipientAddressForPreview"
            invalid = false
            estimating = true
        }
        compose.onNodeWithText("Расчёт комиссии…").assertExists()
        next.assertIsNotEnabled()
        compose.runOnIdle {
            estimating = false
            fee = BigDecimal("0.27")
        }
        compose.onNodeWithText("0,27 TRX").assertExists()
        next.assertIsEnabled()

        compose.onNodeWithContentDescription("Скопировать адрес").assertExists()
        compose.onNodeWithContentDescription("Очистить адрес").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("", address) }
        next.assertIsNotEnabled()
        compose.runOnIdle {
            fee = null
            warning = "Сеть TRON недоступна. Повторите попытку позже."
        }
        compose.onNodeWithText("Сеть TRON недоступна", substring = true).assertExists()
        next.assertIsNotEnabled()
    }

    @Test
    fun copyClearAndPasteKeepTheWholeRecipient() = checkRecipientClipboard(dark = false)

    @Test
    fun copyClearAndPasteKeepTheWholeRecipientInDarkTheme() = checkRecipientClipboard(dark = true)

    private fun checkRecipientClipboard(dark: Boolean) {
        val recipient = "TExampleRecipientAddressForPreview"
        address = recipient
        open(dark)

        compose.onNodeWithContentDescription("Скопировать адрес").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Очистить адрес").performClick()
        compose.runOnIdle { assertEquals("", address) }
        compose.onNodeWithContentDescription("Вставить адрес").performClick()
        compose.waitUntil(timeoutMillis = 3_000) { address == recipient }
    }

    @Test
    fun longAmountAndRecipientStayEditableWhileScrolling() {
        balance = BigDecimal("123456789.123456")
        open()

        compose.onNodeWithText("Макс.").performClick()
        compose.runOnIdle { assertEquals("123456789.123456", amount) }
        compose.onNodeWithContentDescription("Сумма перевода").performClick().assertIsFocused()
            .performTextReplacement("5,000006")

        compose.onNodeWithContentDescription("Адрес получателя").performScrollTo().performClick()
            .assertIsFocused().performTextReplacement("TExampleRecipientAddressForPreview")
        compose.runOnIdle {
            assertEquals("5.000006", amount)
            assertEquals("TExampleRecipientAddressForPreview", address)
        }
        compose.onNodeWithText("Далее").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
    }

    private fun open(dark: Boolean = false) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                SendForm(
                    token = TokenType.TRX,
                    balance = balance,
                    address = address,
                    amount = amount,
                    rate = BigDecimal("0.28"),
                    invalidAddress = invalid,
                    warning = warning,
                    estimating = estimating,
                    commission = fee,
                    onAddressChange = { address = it },
                    onAmountChange = { amount = it },
                    onContinue = { error("Unexpected review") },
                    onBack = { back++ },
                )
            }
        }
    }
}
