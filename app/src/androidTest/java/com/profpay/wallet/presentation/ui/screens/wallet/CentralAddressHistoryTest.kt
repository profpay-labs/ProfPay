package com.profpay.wallet.presentation.ui.screens.wallet

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralHistory
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralHistoryScreen
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CentralAddressHistoryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private var back = false
    private val transfers = listOf(
        tx(1, 12, 17, 2_960_000),
        tx(2, 11, 24, 6, "TSFPYExampleFirstt1iT8"),
        tx(3, 11, 24, 5_440_000),
        tx(4, 10, 21, 5_440_000),
        tx(5, 10, 21, 2_960_000),
        tx(6, 7, 7, 1, "TMFdPExampleOtherwPDyN"),
    )
    private var history by mutableStateOf(
        CentralHistory.from("central", 4_919_770.toBigInteger(), emptyList(), transfers),
    )

    @Test
    fun keepsLayoutInBothThemesAndOpensTheSelectedOperation() {
        show()
        compose.onNodeWithText("4,91977").assertIsDisplayed()
        compose.onNodeWithText("+5,440006 TRX").assertIsDisplayed()
        compose.onNodeWithText("+0,000006 TRX").assertIsDisplayed()
        val bounds = dates()
        capture("light")

        compose.runOnIdle { dark = true }
        assertEquals(bounds, dates())
        capture("dark")

        compose.onNodeWithText("+0,000006 TRX").performClick()
        compose.onNodeWithText("Детали операции").assertIsDisplayed()
        compose.onNodeWithText("TSFPY...t1iT8").assertIsDisplayed()
        compose.onNodeWithText("К истории").performClick()
        compose.onNodeWithText("Детали операции").assertDoesNotExist()
        compose.onNodeWithContentDescription("Назад").performClick()
        assertTrue(back)
    }

    @Test
    fun expandedDatesAndMaskSurviveUpdatesAndNeverRevealAmountsInDetails() {
        show()
        day("24 ноября").performClick()
        compose.onNodeWithText("+0,000006 TRX").assertDoesNotExist()
        day("21 октября").performClick()
        compose.onNodeWithText("+5,44 TRX").assertIsDisplayed()
        compose.onNodeWithContentDescription("Скрыть суммы").performClick()

        compose.runOnIdle {
            val updates = listOf(tx(7, 12, 18, 123)) + transfers
            history = CentralHistory.from(history.address, 9.toBigInteger(), emptyList(), updates)
        }
        compose.onNodeWithText("4,91977").assertDoesNotExist()
        compose.onNodeWithText("0,000009").assertDoesNotExist()
        compose.onNodeWithText("+8,40 TRX").assertDoesNotExist()
        compose.onAllNodesWithText("От TMCxx...cGyzY")[0].performClick()
        compose.onNodeWithText("Детали операции").assertIsDisplayed()
        compose.onNodeWithText("+2,96 TRX").assertDoesNotExist()
        compose.onNodeWithContentDescription("Закрыть").performClick()

        compose.onNodeWithContentDescription("Показать суммы").performClick()
        compose.onNodeWithText("0,000009").assertIsDisplayed()
        compose.onNodeWithText("+0,000006 TRX").assertDoesNotExist()
        compose.onNodeWithText("+5,44 TRX").assertIsDisplayed()
        compose.runOnIdle { history = history.copy(days = emptyList()) }
        compose.onNodeWithText("Операций пока нет").assertIsDisplayed()
    }

    @Test
    fun compactScreenKeepsLastTransferReachableWithLargeFonts() {
        history = history.copy(balanceSun = 123_456_789_123_456L.toBigInteger())
        show(Modifier.size(320.dp, 600.dp), fontScale = 1.3f)
        capture("compact")
        day("17 декабря").performClick()
        day("24 ноября").performClick()

        val list = compose.onNode(hasScrollToIndexAction())
        val navigation = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot
        list.performTouchInput { swipeUp(startY = height * 0.6f) }
        val lastDay = day("7 июля").assertIsDisplayed()
        assertTrue(lastDay.fetchSemanticsNode().boundsInRoot.bottom < navigation.top)
        lastDay.performTouchInput { click() }

        val transfer = compose.onNodeWithText("От TMFdP...wPDyN").assertIsDisplayed()
        assertTrue(transfer.fetchSemanticsNode().boundsInRoot.bottom < navigation.top)
        capture("compact-bottom")
        transfer.performTouchInput { click() }
        compose.onNodeWithText("TMFdP...wPDyN").assertIsDisplayed()
    }

    @Test
    fun outgoingAndFailedTransfersHaveTheirOwnDirectionAndStatus() {
        val sent = tx(10, 12, 17, 3_000_000).copy(senderAddress = "central", receiverAddress = "TOtherExampleAddress12345")
        val failed = tx(11, 12, 17, 12).copy(statusCode = TransactionStatusCode.FAILED)
        history = CentralHistory.from(history.address, history.balanceSun, listOf(sent), listOf(transfers.first(), failed))

        show()
        compose.onNodeWithText("−0,04 TRX").assertIsDisplayed()
        compose.onNodeWithText("Ошибка · От TMCxx...cGyzY").assertIsDisplayed()
        compose.onNodeWithText("На TOthe...12345").performClick()
        compose.onNodeWithText("Отправлено").assertIsDisplayed()
        compose.onNodeWithText("Получатель").assertIsDisplayed()
    }

    @Test
    fun notificationWaitsForItsLocalIdWhenAnotherTransferHasTheSameHash() {
        val target = transfers.last()
        val other = target.copy(
            transactionId = target.transactionId + 1,
            senderAddress = "TOtherExampleAddress12345",
            timestamp = target.timestamp + 1,
        )
        val received = transfers.dropLast(1) + other
        history = CentralHistory.from(history.address, history.balanceSun, emptyList(), received)

        show(initialTransactionId = target.transactionId)
        compose.onNodeWithText("Детали операции").assertDoesNotExist()

        compose.runOnIdle {
            history = CentralHistory.from(history.address, history.balanceSun, emptyList(), received + target)
        }

        compose.onNodeWithText("Детали операции").assertIsDisplayed()
        compose.onNodeWithText("TMFdP...wPDyN").assertIsDisplayed()
        compose.onNodeWithText("TOthe...12345").assertDoesNotExist()
        compose.onNodeWithText("К истории").performClick()
        compose.onNodeWithText("Детали операции").assertDoesNotExist()
    }

    private fun dates() = listOf("17 декабря", "24 ноября", "21 октября", "7 июля")
        .map { day(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }

    private fun day(value: String) = compose.onNodeWithContentDescription(value, substring = true)

    private fun show(
        modifier: Modifier = Modifier,
        fontScale: Float = 1f,
        initialTransactionId: Long? = null,
    ) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(modifier.testTag("wallet"), bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    CompositionLocalProvider(
                        LocalBottomPadding provides padding.calculateBottomPadding().value,
                        LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    ) {
                        CustomScaffoldWallet(headerHeight = 250.dp) { bottomPadding ->
                            CentralHistoryScreen(
                                history = history,
                                bottomPadding = bottomPadding.dp,
                                initialTransactionId = initialTransactionId,
                                header = { showNetwork ->
                                    CustomTopAppBar(
                                        title = stringResource(R.string.central_history_title),
                                        goToBack = { back = true },
                                        showNetwork = showNetwork,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun tx(id: Long, month: Int, day: Int, sun: Long, sender: String = "TMCxxExampleAddresscGyzY"): TransactionSummary {
        val date = LocalDate.of(LocalDate.now().year, month, day)
        return TransactionSummary(
            walletId = 0, transactionId = id, txId = "event-$id", senderAddress = sender, receiverAddress = "central",
            tokenName = "TRX", amount = sun.toBigInteger(), timestamp = date.atTime(12, 0).atZone(ZoneId.systemDefault())
                .toInstant().toEpochMilli() - id,
            transactionDate = date.toString(), type = TransactionType.CENTRAL_ADDRESS,
            statusCode = TransactionStatusCode.SUCCESS, isProcessed = false,
        )
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.waitForIdle()
        val image = compose.onNodeWithTag("wallet").captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "central-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
