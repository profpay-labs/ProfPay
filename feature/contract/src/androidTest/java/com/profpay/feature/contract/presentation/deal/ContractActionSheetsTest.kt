package com.profpay.feature.contract.presentation.deal

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.domain.contract.model.UserTier
import com.profpay.feature.contract.presentation.deployment.ReissueContractSheet
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ContractActionSheetsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun reissueDealActionsAndExpertAmountsInLightTheme() = checkActions(dark = false)

    @Test
    fun reissueDealActionsAndExpertAmountsInDarkTheme() = checkActions(dark = true)

    private fun checkActions(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        val tier = UserTier("Standard", "standard", 1)
        val participant = DealParticipant(7, 101, "buyer", "buyer-address", tier)
        val deal = Deal(19, 3, 5, "contract-address", 125_500_000, participant, participant, emptyList(), null, null)
        val commission = BigDecimal("2.596")
        val actions = mutableListOf<String>()
        var stage by mutableStateOf(Panel.REISSUE)

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                when (stage) {
                    Panel.REISSUE -> ReissueContractSheet(
                        commission = commission,
                        canSubmit = true,
                        onDismiss = {},
                        onConfirm = { actions.add("reissue") },
                    )
                    Panel.COMPLETE, Panel.REJECT -> DealConfirmationContent(
                        commission = commission,
                        canSubmit = true,
                        onClose = {},
                        onConfirm = { actions.add(stage.name) },
                    )
                    Panel.EXPERT -> ExpertDecisionSheet(
                        contract = deal,
                        canSubmit = true,
                        onDismiss = {},
                        onConfirm = { seller, buyer -> actions.add("$seller/$buyer") },
                    )
                }
            }
        }

        compose.onNodeWithText("Перевыпуск контракта").assertIsDisplayed()
        compose.onNodeWithText("2.596 ").assertIsDisplayed()
        capture("reissue-$theme")
        compose.onNodeWithText("Подтвердить").performClick()

        for (action in listOf(Panel.COMPLETE, Panel.REJECT)) {
            compose.runOnIdle { stage = action }
            compose.onNodeWithText("2.596").assertIsDisplayed()
            compose.onNodeWithText("Продолжить").performClick()
        }
        capture("deal-confirmation-$theme")

        compose.runOnIdle { stage = Panel.EXPERT }
        compose.onNodeWithText("Введите сумму").assertIsDisplayed()
        compose.onNodeWithText("Отправить на рассмотрение").assertIsNotEnabled()
        compose.onAllNodesWithText("MAX")[0].performClick()
        capture("expert-$theme")
        compose.onNodeWithText("Отправить на рассмотрение").performClick()

        val expected = listOf("reissue", "COMPLETE", "REJECT", "${deal.amount}/${BigInteger.ZERO}")
        compose.runOnIdle { assertEquals(expected, actions) }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.waitForIdle()
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private enum class Panel { REISSUE, COMPLETE, REJECT, EXPERT }
}
