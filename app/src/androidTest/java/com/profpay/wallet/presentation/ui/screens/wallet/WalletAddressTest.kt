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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.transfer.presentation.receipt.CommissionUiState
import com.profpay.feature.transfer.presentation.receipt.GeneralReceiptConfirmation
import com.profpay.feature.wallet.presentation.address.AddressScreen
import com.profpay.feature.wallet.presentation.history.GroupedTransactions
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigInteger
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WalletAddressTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val cells = (1..3).map { number ->
        WalletAddressLocal(
            id = number.toLong(), walletId = 1, blockchainName = "Tron", address = "TCell0${number}DemoWalletAddressNumber0000${number}",
            publicKey = "", isGeneralAddress = number == 1, sotIndex = (number - 1).toByte(), sotDerivationIndex = number - 1,
        )
    }
    private val address = cells.last().address
    private var entry by mutableStateOf(
        AddressWithTokensLocal(
            cells.last(),
            listOf(
                TokenBalanceLocal(1, "USDT", 2_000_001.toBigInteger(), BigInteger.ONE),
                TokenBalanceLocal(2, "TRX", BigInteger.ZERO, BigInteger.ZERO),
            ),
        ),
    )
    private var dark by mutableStateOf(false)
    private var token by mutableStateOf(TokenType.USDT)
    private var event = ""

    private val history = GroupedTransactions.from(
        sent = listOf(
            tx(2, address, "TKPWEExampleDestinationiSjT8", 3, 16, 8, TransactionType.SEND),
            tx(4, address, cells.first().address, 5, 10, 21, TransactionType.BETWEEN_YOURSELF),
        ),
        received = listOf(
            tx(1, cells[1].address, address, 2, 18, 42, TransactionType.BETWEEN_YOURSELF),
            tx(3, "TQN6wExampleSource9KvmR", address, 3, 14, 35, TransactionType.RECEIVE),
        ),
    )

    @Test
    fun bothThemesKeepTheLayoutAndTapTargets() {
        show()

        fun bounds() = listOf("Сота 3", "Отправить", "Пополнить", "Все", "Принять на главную")
            .map {
                compose
                    .onNodeWithText(it)
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot
            }

        compose.onNodeWithText("2,00").assertIsDisplayed()
        capture("light")

        val light = bounds()
        assertTrue(light[1].bottom < light[3].top)

        compose.runOnIdle { dark = true }
        assertEquals(light, bounds())
        capture("dark")

        compose.onNodeWithText("Принять на главную").performClick()
        assertEquals("accept:1:2000000", event)
        compose.onNodeWithText("Сота 2 → Сота 3").performClick()
        assertEquals("details:1", event)
        compose.onNodeWithText("Отправить").performClick()
        assertEquals("send:3:USDT", event)
        compose.onNodeWithText("Пополнить").performClick()
        assertEquals("receive:3:USDT", event)
        compose.onNodeWithContentDescription("Назад").performClick()
        assertEquals("back", event)
    }

    @Test
    fun filtersWorkByTapAndSwipeAndChangingAssetReplacesHistory() {
        show()

        compose.onNodeWithText("Исходящие").performClick()
        compose.onNodeWithText("Исходящие").assertIsSelected()
        compose.onNodeWithText("Принять на главную").assertIsNotDisplayed()

        compose.onNodeWithText("−3,00 USDT").assertIsDisplayed().performTouchInput { swipeLeft() }
        compose.onNodeWithText("Входящие").assertIsSelected()
        compose.onNodeWithText("Принять на главную").assertIsDisplayed()
        compose.onNodeWithText("Отправлено").assertIsNotDisplayed()

        compose.onNodeWithText("Все").performClick()
        compose.onNode(hasText("USDT") and hasClickAction()).performClick()
        compose.onNodeWithText("TRX").performClick()

        compose.onNodeWithText("Операций пока нет").assertIsDisplayed()
        compose.onNodeWithText("Отправить").assertDoesNotExist()
        compose.onNodeWithText("0,00").assertIsDisplayed()
        compose.onNodeWithText("Пополнить").performClick()
        assertEquals("receive:3:TRX", event)
    }

    @Test
    fun mainAddressRequiresConfirmationAndArchiveNeverShowsCellZero() {
        entry = entry.copy(address = cells.first())
        show()
        compose.onNodeWithText("Главная сота").assertIsDisplayed()
        compose.onNodeWithText("Принять на главную").assertDoesNotExist()
        compose.onNodeWithText("Пополнить").performClick()
        compose.onNodeWithText("Закрыть").performClick()
        assertEquals("", event)
        compose.onNodeWithText("Пополнить").performClick()
        compose.onNodeWithText("Всё равно открыть").performClick()
        assertEquals("receive:1:USDT", event)

        compose.runOnIdle { entry = entry.copy(address = cells.last().copy(sotIndex = -1)) }
        compose.onNodeWithText("Архивная сота").assertIsDisplayed()
        compose.onNodeWithText("Сота 0").assertDoesNotExist()
        compose.onNodeWithText("TCell03...er00003", substring = true).performClick()
        sheetItem("Адрес").performClick()
        sheetItem(address).assertIsDisplayed()
        compose.onNodeWithContentDescription("Закрыть").performClick()
    }

    @Test
    fun addressSheetKeepsItsRowsAndActionsInBothThemes() {
        entry = entry.copy(address = cells.first())
        show()

        compose.onNodeWithText("TCell01...er00001").performClick()
        val rows = listOf("Адрес", "Сеть", "Доступно", "Отправить", "Пополнить")

        fun positions() = rows.map { sheetItem(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }

        sheetItem("TRON").assertIsDisplayed()
        sheetItem("2,00 USDT").assertIsDisplayed()
        val light = positions()
        assertTrue(light.zipWithNext().all { (above, below) -> above.bottom < below.top })
        capture("details-light", sheet = true)

        compose.runOnIdle { dark = true }
        assertEquals(light, positions())
        capture("details-dark", sheet = true)

        sheetItem("Адрес").performClick()
        sheetItem(cells.first().address).assertIsDisplayed()
        sheetItem("Отправить").performClick()
        assertEquals("send:1:USDT", event)
        compose.onNodeWithText("TCell01...er00001").performClick()
        sheetItem("Пополнить").performClick()
        compose.onNodeWithText("Всё равно открыть").performClick()
        assertEquals("receive:1:USDT", event)
    }

    @Test
    fun assetSheetMarksTheActiveCurrencyAndKeepsTheSameCell() {
        show()
        compose.onNode(hasText("USDT") and hasClickAction()).performClick()
        sheetItem("Актив").assertIsDisplayed()
        val first = sheetItem("USDT").assertIsSelected().fetchSemanticsNode().boundsInRoot
        val second = sheetItem("TRX").fetchSemanticsNode().boundsInRoot
        assertTrue(first.bottom < second.top)
        capture("assets-light", sheet = true)

        compose.runOnIdle { dark = true }
        assertEquals(first, sheetItem("USDT").assertIsSelected().fetchSemanticsNode().boundsInRoot)
        assertEquals(second, sheetItem("TRX").fetchSemanticsNode().boundsInRoot)
        capture("assets-dark", sheet = true)
        sheetItem("TRX").performClick()
        compose.onNodeWithText("Актив").assertDoesNotExist()
        compose.onNodeWithText("Сота 3").assertIsDisplayed()
        compose.onNode(hasText("TRX") and hasClickAction()).performClick()
        sheetItem("TRX").assertIsSelected()
        compose.onNodeWithContentDescription("Закрыть").performClick()

        compose.onNodeWithText("TCell03...er00003").performClick()
        sheetItem("0,00 TRX").assertIsDisplayed()
        sheetItem("Отправить").assertDoesNotExist()
        sheetItem("Пополнить").performClick()
        assertEquals("receive:3:TRX", event)
    }

    @Test
    fun compactScreenCanRevealTheLastTransferAboveTheNavigationBar() {
        entry = entry.copy(tokens = listOf(entry.tokens.first().copy(balance = 123456789012L.toBigInteger())))
        show(Modifier.size(320.dp, 600.dp), fontScale = 1.3f)
        compose.onNodeWithText("123\u00A0456,789011").assertIsDisplayed()
        compose.onNodeWithTag("wallet").performTouchInput {
            swipeUp(startY = height * 0.32f, endY = height * 0.08f)
        }

        val vertical = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        val lastIndex = history.all.sumOf { it.size + 1 } - 1
        compose.onNode(hasScrollToIndexAction() and vertical).performScrollToIndex(lastIndex)

        val row = compose.onNodeWithText("Сота 3 → Главная сота").assertIsDisplayed()
        val navigation = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode()
        assertTrue(row.fetchSemanticsNode().boundsInRoot.bottom <= navigation.boundsInRoot.top)
        capture("compact")

        row.performTouchInput { click() }
        assertEquals("details:4", event)
    }

    @Test
    fun confirmationUsesTheSelectedAmountAndWaitsForItsOwnQuote() {
        var selected by mutableStateOf(history.receiver.first().first())
        var quote by mutableStateOf<CommissionUiState>(CommissionUiState.Loading)
        var sending by mutableStateOf(false)

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                GeneralReceiptConfirmation(
                    transaction = selected,
                    source = "Сота 3",
                    quote = quote,
                    activationFee = BigInteger.ONE,
                    sending = sending,
                    onDismiss = { event = "close" },
                    onConfirm = { _, fee -> event = "confirm:${selected.transactionId}:$fee" },
                )
            }
        }

        compose.onNodeWithText("2,00 USDT").assertIsDisplayed()
        compose.onNodeWithText("Подтвердить").assertIsNotEnabled()

        compose.runOnIdle { quote = CommissionUiState.Error("Нет сети") }
        compose.onNodeWithText("Нет сети").assertIsDisplayed()
        compose.onNodeWithText("Подтвердить").assertIsNotEnabled()

        compose.runOnIdle {
            selected = history.receiver.first().last()
            quote = CommissionUiState.Loading
        }
        compose.onNodeWithText("2,00 USDT").assertDoesNotExist()
        compose.onNodeWithText("3,00 USDT").assertIsDisplayed()
        compose.onNodeWithText("Подтвердить").assertIsNotEnabled()

        compose.runOnIdle { quote = CommissionUiState.Success(EstimateCommissionResult("125000", emptyList(), 42)) }
        compose.onNodeWithText("0,125 TRX").assertIsDisplayed()
        compose.onNodeWithText("0,000001 TRX").assertIsDisplayed()

        compose.onNodeWithText("Подтвердить").performClick()
        assertEquals("confirm:3:125000", event)

        compose.runOnIdle { sending = true }
        compose.onNodeWithText("Перевод обрабатывается").assertIsNotEnabled()
    }

    private fun show(modifier: Modifier = Modifier, fontScale: Float = 1f) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(modifier.testTag("wallet"), bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    val density = Density(LocalDensity.current.density, fontScale)

                    CompositionLocalProvider(LocalDensity provides density) {
                        CustomScaffoldWallet(headerHeight = 340.dp) {
                            AddressScreen(
                                entry = entry,
                                cells = cells.associateBy { it.address },
                                token = token,
                                history = if (token == TokenType.USDT) {
                                    history
                                } else {
                                    GroupedTransactions.from(emptyList(), emptyList())
                                },
                                onBack = { event = "back" },
                                onTokenChange = { token = it },
                                onSend = { event = "send:${it.id}:$token" },
                                onReceive = { event = "receive:${entry.address.id}:$token" },
                                onDetails = { event = "details:${it.transactionId}" },
                                onAccept = { event = "accept:${it.transactionId}:${it.amount}" },
                                bottomPadding = padding.calculateBottomPadding(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun tx(id: Long, from: String, to: String, amount: Int, hour: Int, minute: Int, type: TransactionType) =
        TransactionSummary(
            walletId = 1, transactionId = id, txId = "event$id", senderAddress = from, receiverAddress = to,
            tokenName = "USDT", amount = (amount * 1_000_000).toBigInteger(),
            timestamp = LocalDateTime
                .of(2026, 11, 24, hour, minute)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli(),
            transactionDate = "2026-11-24", type = type, statusCode = TransactionStatusCode.SUCCESS, isProcessed = id != 1L,
        )

    private fun sheetItem(label: String) = compose.onNode(hasText(label) and hasAnyAncestor(isPopup()))

    private fun capture(name: String, sheet: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.waitForIdle()
        val image = if (sheet) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        } else {
            compose.onNodeWithTag("wallet").captureToImage().asAndroidBitmap()
        }
        File(compose.activity.cacheDir, "address-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
