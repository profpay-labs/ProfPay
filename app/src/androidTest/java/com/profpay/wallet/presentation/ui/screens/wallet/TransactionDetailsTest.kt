package com.profpay.wallet.presentation.ui.screens.wallet

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlSignal
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.model.RiskLevel
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.feature.transfer.presentation.details.TXDetailsViewModel
import com.profpay.feature.transfer.presentation.details.TransactionDetailsRoute
import com.profpay.feature.transfer.presentation.details.TransactionDetailsScreen
import com.profpay.feature.transfer.presentation.details.aml.AmlFeeState
import com.profpay.feature.transfer.presentation.details.aml.AmlSection
import com.profpay.feature.transfer.presentation.details.aml.AmlUiState
import com.profpay.feature.transfer.presentation.navigation.TransactionDetails
import com.profpay.wallet.notification.NotificationTarget
import com.profpay.wallet.presentation.connection.ConnectionHost
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.navigation.navigateToNotification
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigInteger
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class TransactionDetailsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val date = LocalDateTime.of(2026, 11, 25, 0, 47).atZone(ZoneId.systemDefault())
    private var tx by mutableStateOf(
        Transaction(
            id = 1,
            txId = "deaa5347" + "0".repeat(48) + "a84a424c",
            senderAddressId = null,
            receiverAddressId = 2,
            senderAddress = "TNyKtvpf3G7pFC9kYnRQQbtN5sq1NSrEi4",
            receiverAddress = "TB3oEjFiNpeRZw6pwXQnY6eN6AycPwMCku",
            walletId = 1,
            tokenName = "TRX",
            amount = BigInteger.ONE,
            timestamp = date.toInstant().toEpochMilli(),
            status = TransferOutcome.CONFIRMED.name,
            isProcessed = true,
            type = TransactionType.RECEIVE,
            statusCode = TransactionStatusCode.SUCCESS,
            commission = BigInteger.ZERO,
        ),
    )
    private val report = AmlReport(
        id = 1,
        amlId = "sample",
        riskScore = 84.7,
        status = AmlStatus.SUCCESS,
        createdAtSeconds = date.plusMinutes(2).toEpochSecond(),
        signals = listOf(
            AmlSignal("Биржи", 14.1, RiskLevel.LOW),
            AmlSignal("Обменники", 19.5, RiskLevel.MEDIUM),
            AmlSignal("Миксеры", 66.4, RiskLevel.HIGH),
        ),
    )
    private var state by mutableStateOf<AmlUiState>(AmlUiState.Success(report))
    private var fee by mutableStateOf<AmlFeeState>(AmlFeeState.Ready(AmlPaymentQuote(5_000_000, 0, 5_000_000, "collector", "central")))
    private var paying by mutableStateOf(false)
    private var connection by mutableStateOf(ConnectionState())
    private lateinit var messages: WalletMessages
    private var downloaded = 0
    private val paid = mutableListOf<Long>()
    private var refreshes = 0
    private var renewals = 0
    private var copied = ""
    private var url = ""

    @Test
    fun lightReceiptAndReport() = checkReceipt(dark = false)

    @Test
    fun darkReceiptAndReport() = checkReceipt(dark = true)

    @Test
    fun lightSuccessCapsuleLeavesTheAmountVisible() = checkCapsule(dark = false)

    @Test
    fun darkSuccessCapsuleLeavesTheAmountVisible() = checkCapsule(dark = true)

    private fun checkCapsule(dark: Boolean) {
        render(dark)
        var opened = 0
        val theme = if (dark) "dark" else "light"

        fun checkPosition(label: String, name: String) {
            val notice = compose.onNodeWithText(label).assertIsDisplayed()
            val title = compose.onNodeWithText("Детали операции").fetchSemanticsNode().boundsInRoot
            val direction = compose.onNodeWithText("Получено").fetchSemanticsNode().boundsInRoot
            val bounds = notice.fetchSemanticsNode().boundsInRoot
            assertTrue(title.bottom <= bounds.top && bounds.bottom <= direction.top)
            compose.onNodeWithText("+0,000001 TRX").assertIsDisplayed()

            if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
                saveScreen("capsule-$name-$theme", compose.onRoot().captureToImage().asAndroidBitmap())
            }
        }

        compose.runOnIdle { messages.success("PDF сохранён") { opened++ } }
        checkPosition("PDF сохранён", "pdf")
        compose.onNodeWithText("Открыть").performClick()
        compose.onNodeWithText("PDF сохранён").assertDoesNotExist()
        assertEquals(1, opened)

        compose.runOnIdle { messages.success("Адрес скопирован") }
        checkPosition("Адрес скопирован", "copy")
        compose.onNodeWithText("Открыть").assertDoesNotExist()
        compose.onNodeWithText("Адрес скопирован").performClick()
        compose.onNodeWithText("Адрес скопирован").assertDoesNotExist()
    }

    private fun checkReceipt(dark: Boolean) {
        render(dark)
        compose.onNodeWithText("+0,000001 TRX").assertIsDisplayed()
        compose.onNodeWithText("≈ 0,00000027 $").assertIsDisplayed()
        compose.onNodeWithText("Обработано").assertIsDisplayed()
        compose.onNodeWithText(tx.senderAddress).assertIsDisplayed()
        compose.onNodeWithText(tx.receiverAddress).assertIsDisplayed()
        compose.onNodeWithText("84,70%").assertExists()

        val theme = if (dark) "dark" else "light"
        saveScreen("receipt-$theme", compose.onRoot().captureToImage().asAndroidBitmap())

        scrollToReport()
        compose.onNodeWithText("Расшифровка").assertIsDisplayed().performClick()
        compose.onNodeWithText("Отчёт AML").assertIsDisplayed()
        compose.onNodeWithText("Биржи").assertIsDisplayed()
        compose.onNodeWithText("Миксеры").assertExists()
        compose.onNodeWithText("66,4 %").assertExists()
        captureSheet("report-$theme")

        compose.onNodeWithText("Скачать PDF").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, downloaded) }
        compose.onNodeWithText("PDF").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(2, downloaded) }
    }

    @Test
    fun addressAndHashActionsUseCompleteValues() {
        render()
        compose.onNodeWithContentDescription("Скопировать адрес отправителя").performClick()
        assertEquals(tx.senderAddress, copied)
        compose.onNodeWithContentDescription("Скопировать адрес получателя").performClick()
        assertEquals(tx.receiverAddress, copied)
        compose.onNodeWithContentDescription("Скопировать хеш транзакции").performScrollTo().performClick()
        assertEquals(tx.txId, copied)
        compose.onNodeWithText("Tronscan").performClick()
        assertEquals("https://tronscan.org/#/transaction/${tx.txId}", url)

        compose.onNodeWithText(tx.senderAddress).performClick()
        compose.onNodeWithText("Открыть в Tronscan").performClick()
        assertEquals("https://tronscan.org/#/address/${tx.senderAddress}", url)
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.onNodeWithText("Хеш транзакции").performClick()
        compose.onNodeWithText(tx.txId).assertIsDisplayed()
    }

    @Test
    fun emptyPendingAndUnavailableHaveDifferentActions() {
        state = AmlUiState.Missing
        render()
        saveScreen("missing", compose.onRoot().captureToImage().asAndroidBitmap())
        val offer = "Получить отчёт · 5 TRX"
        scrollToReport()
        compose.onNodeWithText(offer).assertIsDisplayed().performClick()
        compose.onNodeWithText("Подтвердить оплату").assertIsEnabled()
        compose.onNodeWithText("Комиссия сервиса").assertIsDisplayed()
        compose.onNodeWithText("К оплате").assertIsDisplayed()
        compose.onNodeWithText("Wallet 1").assertIsDisplayed()
        captureSheet("payment")
        compose.onNodeWithContentDescription("Закрыть").performClick()
        assertTrue(paid.isEmpty())

        compose.onNodeWithText(offer).performClick()
        compose.onNodeWithText("Подтвердить оплату").performClick()
        compose.runOnIdle { assertEquals(listOf(5_000_000L), paid) }
        compose.onNodeWithText(offer).assertDoesNotExist()
        compose.onNodeWithText("Обрабатываем оплату").assertExists()

        compose.runOnIdle {
            paying = false
            state = AmlUiState.Pending()
        }
        compose.onNodeWithText(offer).assertDoesNotExist()
        compose.onNodeWithText("Проверить статус").performScrollTo().performClick()
        compose.runOnIdle { state = AmlUiState.Error("Сервис AML временно недоступен") }
        compose.onNodeWithText("Повторить запрос").performScrollTo().performClick()
        compose.onNodeWithText(offer).assertDoesNotExist()
        assertEquals(2, refreshes)
        assertEquals(1, paid.size)
    }

    @Test
    fun renewalWithoutSignalsDoesNotOfferAnotherPayment() {
        state = AmlUiState.Success(report.copy(signals = emptyList()))
        render()
        scrollToReport()
        compose.onNodeWithText("Расшифровка").performClick()
        compose.onNodeWithText("Обновить").performScrollTo().performClick()
        compose.onNodeWithText("Подтвердить оплату").assertDoesNotExist()
        assertEquals(1, renewals)
        assertTrue(paid.isEmpty())
    }

    @Test
    fun riskChangesUpdateReceiptInPlace() {
        state = AmlUiState.Success(report.copy(riskScore = 12.4))
        render(dark = true)
        compose.onNodeWithText("Низкий риск").assertExists()
        compose.onNodeWithText("12,40%").assertExists()
        saveScreen("low-dark", compose.onRoot().captureToImage().asAndroidBitmap())

        compose.runOnIdle { state = AmlUiState.Success(report.copy(riskScore = 56.2)) }
        compose.onNodeWithText("Средний риск").assertExists()
        compose.onNodeWithText("56,20%").assertExists()
        compose.onNodeWithText("Низкий риск").assertDoesNotExist()
    }

    @Test
    fun confirmsServiceAndBandwidthInOnePayment() = checkAmlConfirmation(dark = false)

    @Test
    fun darkConfirmationShowsTheSameBreakdownAndAmount() = checkAmlConfirmation(dark = true)

    private fun checkAmlConfirmation(dark: Boolean) {
        state = AmlUiState.Missing
        fee = AmlFeeState.Ready(AmlPaymentQuote(1_000_000, 909_375, 1_909_375, "collector", "central"))
        render(dark)

        scrollToReport()
        compose.onNodeWithText("Получить отчёт · 1,909375 TRX").assertIsDisplayed().performClick()
        compose.waitUntil(5_000) { compose.onNodeWithText("Комиссия сервиса").isDisplayed() }
        captureSheet(if (dark) "aml-payment-dark" else "aml-payment-light")
        compose.onNodeWithText("Комиссия сервиса").assertIsDisplayed()
        compose.onNodeWithText("1 TRX").assertIsDisplayed()
        compose.onNodeWithText("Ресурс Bandwidth").assertIsDisplayed()
        compose.onNodeWithText("0,909375 TRX").assertIsDisplayed()
        compose.onNodeWithText("К оплате").assertIsDisplayed()
        compose.onNodeWithText("1,909375 TRX").assertIsDisplayed()
        compose.onNodeWithText("Оплата с центрального адреса").assertIsDisplayed()
        assertTrue(paid.isEmpty())

        compose.onNodeWithText("Подтвердить оплату").performClick()
        compose.runOnIdle { assertEquals(listOf(1_909_375L), paid) }
    }

    @Test
    fun priceRetryNeverSubmitsPayment() {
        state = AmlUiState.Missing
        fee = AmlFeeState.Unavailable
        render()
        compose.onNodeWithText("Получить отчёт · 5 TRX").assertDoesNotExist()
        scrollToReport()
        compose.onNodeWithText("Повторить запрос цены").assertIsDisplayed().performClick()
        compose.onNodeWithText("Получить отчёт · 5 TRX").assertIsEnabled()
        assertTrue(paid.isEmpty())
    }

    @Test
    fun previousReportRemainsAvailableWhileRenewing() {
        state = AmlUiState.Success(report.copy(riskScore = 12.4), refreshing = true)
        render(dark = true)
        compose.onNodeWithText("Низкий риск").assertExists()
        compose.onNodeWithText("Обновляем отчёт").assertExists()
        scrollToReport()
        compose.onNodeWithText("Расшифровка").assertIsDisplayed().performClick()
        compose.onNodeWithText("Отчёт AML").assertIsDisplayed()
        compose.onNodeWithText("Обновляем").assertIsNotEnabled()
        compose.onNodeWithText("Скачать PDF").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, downloaded) }
        assertTrue(paid.isEmpty())
    }

    private fun scrollToReport() {
        // performScrollTo может оставить последнюю строку под плавающей навигацией.
        compose.onRoot().performTouchInput {
            swipe(Offset(centerX, height * .74f), Offset(centerX, height * .28f))
        }
    }

    @Test
    fun offlineReportCanBeReadButCannotBeRenewedOrDownloaded() {
        render()
        compose.runOnIdle { connection = ConnectionState(internet = false) }
        scrollToReport()
        compose.onNodeWithText("PDF").assertIsNotEnabled()
        compose.onNodeWithText("Расшифровка").assertIsDisplayed().performClick()
        compose.onNodeWithText("Отчёт AML").assertIsDisplayed()
        compose.onNodeWithText("Скачать PDF").assertIsNotEnabled()
        compose.onNodeWithText("Обновить").assertIsNotEnabled()
        assertTrue(paid.isEmpty())
        assertEquals(0, downloaded)
    }

    @Test
    fun outgoingTransferKeepsCommissionAndPartialResults() {
        tx = tx.copy(
            type = TransactionType.SEND,
            senderAddressId = 2,
            receiverAddressId = null,
            amount = 12_345_678.toBigInteger(),
            tokenName = "USDT",
            commission = 123_456.toBigInteger(),
        )
        render()
        compose.onNodeWithText("−12,345678 USDT").assertIsDisplayed()
        compose.onNodeWithText("Проверка AML").assertDoesNotExist()
        compose.onNodeWithText("0,123456 TRX").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { tx = tx.copy(status = TransferOutcome.ONLY_MAIN.name) }
        compose.onNodeWithText("Не списана").assertExists()
        compose.onNodeWithText("Перевод прошёл, комиссия не списана").assertExists()
        compose.runOnIdle { tx = tx.copy(status = TransferOutcome.ONLY_COMMISSION.name) }
        compose.onNodeWithText("Списана только комиссия").assertExists()
        compose.onNodeWithText("Отправлено").assertDoesNotExist()
    }

    @Test
    fun focusedEntryRevealsTheAmlReportWithoutManualScrolling() {
        render(focusAml = true)

        compose.onNodeWithText("Расшифровка").assertIsDisplayed()
    }

    @Test
    fun notificationReplacesOpenTransferWithAnotherRecordOfTheSameHash() {
        val first = tx.copy(receiverAddressId = null)
        val second = first.copy(id = 2L, amount = BigInteger.valueOf(9))
        val transactions = Mockito.mock(TransactionLocalRepository::class.java)
        val wallets = Mockito.mock(WalletProfileLocalRepository::class.java)
        val rates = Mockito.mock(ExchangeRatesLocalRepository::class.java)
        Mockito.`when`(transactions.observeById(first.id)).thenReturn(flowOf(first))
        Mockito.`when`(transactions.observeById(second.id)).thenReturn(flowOf(second))
        runBlocking {
            Mockito.`when`(rates.getRate(BinanceSymbol.TRX_USDT.symbol)).thenReturn(0.27)
        }

        lateinit var navigation: NavHostController
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                val controller = rememberNavController()
                SideEffect { navigation = controller }

                NavHost(controller, startDestination = Route.WalletDetails) {
                    composable<Route.WalletDetails> { Text("Кошелёк") }

                    composable<TransactionDetails> { entry ->
                        val route = entry.toRoute<TransactionDetails>()
                        val details = viewModel {
                            TXDetailsViewModel(
                                wallets, transactions, rates, Dispatchers.IO, route.transactionId, route.focusAml,
                            )
                        }

                        TransactionDetailsRoute(
                            transactionId = route.transactionId,
                            focusAml = route.focusAml,
                            goToBack = { controller.navigateUp() },
                            viewModel = details,
                        )
                    }
                }
            }
        }

        compose.runOnIdle { navigation.navigate(TransactionDetails(first.id)) }
        compose.waitUntil(5_000) { compose.onNodeWithText("+0,000001 TRX").isDisplayed() }

        compose.runOnIdle { navigation.navigateToNotification(NotificationTarget.Transfer(second.id)) }
        compose.waitUntil(5_000) { compose.onNodeWithText("+0,000009 TRX").isDisplayed() }

        compose.runOnIdle { assertTrue(navigation.popBackStack()) }
        compose.onNodeWithText("Кошелёк").assertIsDisplayed()
    }

    private fun render(dark: Boolean = false, focusAml: Boolean = false) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(connection, {}) {
                    Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                        CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                            val host = rememberWalletMessages()
                            SideEffect { messages = host }

                            CustomScaffoldWallet(headerHeight = 310.dp, messages = host) { bottom ->
                                TransactionDetailsScreen(
                                    tx = tx,
                                    walletName = "Wallet 1",
                                    trxRate = 0.27,
                                    onBack = {},
                                    focusAml = focusAml,
                                    hasConnectionIssue = connection.issue != null,
                                    connectionIndicator = { ConnectionCapsule(it, compact = true) },
                                    notice = { SuccessCapsuleSpace() },
                                    onCopy = { copied = it },
                                    onExplore = { url = it },
                                    bottomPadding = bottom.dp,
                                ) {
                                    AmlSection(
                                        state = state,
                                        walletName = "Wallet 1",
                                        fee = fee,
                                        paying = paying,
                                        downloading = false,
                                        canLoadReport = connection.issue == null,
                                        canPay = connection.issue == null,
                                        onRefresh = { refreshes++ },
                                        onRenewReport = { renewals++ },
                                        onRetryFee = { fee = AmlFeeState.Ready(AmlPaymentQuote(5_000_000, 0, 5_000_000, "collector", "central")) },
                                        onPay = {
                                            paid.add(it.totalSun)
                                            paying = true
                                        },
                                        onPdf = { downloaded++ },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun captureSheet(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureReceipts") != "true") return

        compose.waitForIdle()
        saveScreen(name, InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
    }

    private fun saveScreen(name: String, bitmap: Bitmap) {
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
