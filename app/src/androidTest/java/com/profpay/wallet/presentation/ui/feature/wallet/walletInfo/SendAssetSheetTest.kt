package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.feature.home.presentation.components.SendAssetSheet
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SendAssetSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val trx = TokenLocal(addressId = 14, tokenName = "TRX", balance = 2_500_001.toBigInteger())
    private val usdt = TokenLocal(addressId = 71, tokenName = "USDT", balance = 650_000.toBigInteger())
    private var tokens by mutableStateOf(listOf(trx, usdt))
    private var visible by mutableStateOf(true)
    private val selected = mutableListOf<Pair<Long, String>>()

    @Test
    fun availableAmountExcludesFrozenFundsAndUpdatesWhileOpen() {
        tokens = listOf(trx.copy(frozenBalance = 500_000.toBigInteger()), usdt.copy(frozenBalance = usdt.balance))
        open()

        compose.onNodeWithText("2,000001 TRX").assertIsDisplayed()
        compose.onNodeWithText("—").assertIsDisplayed()
        compose.onNodeWithText("USDT", substring = true).assertDoesNotExist()

        compose.runOnIdle { tokens = listOf(usdt) }
        compose.onNodeWithText("TRX", substring = true).assertDoesNotExist()
        compose.onNodeWithText("≈ 0,65 $").assertIsDisplayed()
        captureSendAssetSheet(compose.activity, "assets-single")
        compose.onNodeWithText("0,65 USDT").performClick()
        compose.runOnIdle { assertEquals(listOf(71L to "USDT"), selected) }
    }

    @Test
    fun unsupportedAndUnavailableTokensLeaveClosableEmptyState() {
        tokens = listOf(
            trx.copy(frozenBalance = trx.balance),
            usdt.copy(frozenBalance = usdt.balance + 1.toBigInteger()),
            trx.copy(tokenName = "UNKNOWN"),
        )
        open()

        compose.onNodeWithText("Нет доступных средств").assertIsDisplayed()
        compose.onNodeWithText("Выберите актив").assertDoesNotExist()
        captureSendAssetSheet(compose.activity, "assets-empty")
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.onNodeWithText("Нет доступных средств").assertDoesNotExist()
        compose.runOnIdle { assertTrue(selected.isEmpty()) }
    }

    @Test
    fun hiddenBalancesStayPrivateButBothTokensCanBeSelected() {
        open(hidden = true)

        compose.onNodeWithText("2,500001", substring = true).assertDoesNotExist()
        compose.onNodeWithText("0,65", substring = true).assertDoesNotExist()
        compose.onNodeWithText("≈", substring = true).assertDoesNotExist()
        compose.onNodeWithText("•••• USDT").assertIsDisplayed()
        captureSendAssetSheet(compose.activity, "assets-hidden")
        compose.onNodeWithText("•••• TRX").performClick()
        compose.runOnIdle { assertEquals(listOf(14L to "TRX"), selected) }
    }

    @Test
    fun rapidTapsOnlyOpenOneTransfer() {
        open()
        val first = compose.onNode(hasText("2,500001 TRX") and hasClickAction())
        val second = compose.onNode(hasText("0,65 USDT") and hasClickAction())

        first.assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        first.performClick()
        second.performClick()
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { assertEquals(listOf(14L to "TRX"), selected) }
    }

    @Test
    fun lastRowLeavesSpaceForSystemNavigation() {
        open()

        val row = compose.onNodeWithText("0,65 USDT").assertIsDisplayed().fetchSemanticsNode()
        val padding = with(compose.density) { 19.dp.toPx() }
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val insets = checkNotNull(ViewCompat.getRootWindowInsets(view))
            val safeBottom = view.height - insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom

            assertTrue("Нижняя строка перекрывает навигацию", row.boundsInWindow.bottom + padding <= safeBottom)
        }
    }

    @Test
    fun swipeDownDismissesWithoutChoosingAnAsset() {
        open()
        compose.onNodeWithText("Выберите актив").performTouchInput {
            swipeDown(endY = centerY + 1_000f, durationMillis = 180)
        }
        compose.onNodeWithText("Выберите актив").assertDoesNotExist()
        compose.runOnIdle { assertTrue(selected.isEmpty()) }
    }

    private fun open(hidden: Boolean = false) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                Surface {
                    if (visible) {
                        SendAssetSheet(
                            tokens = tokens,
                            rate = BigDecimal.ZERO,
                            hidden = hidden,
                            onDismiss = { visible = false },
                            onSelect = { id, name -> selected.add(id to name) },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }
}

internal fun captureSendAssetSheet(activity: ComponentActivity, name: String) {
    if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

    val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    File(activity.cacheDir, "$name.png").outputStream().use {
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
    }
}
