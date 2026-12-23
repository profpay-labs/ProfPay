package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.data.config.repository.ThemeRepositoryImpl
import com.profpay.domain.transfer.model.SyncFreshness
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.LoginAlert
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.feature.home.presentation.HomeContent
import com.profpay.feature.home.presentation.HomeUiState
import com.profpay.feature.home.presentation.WalletPortfolio
import com.profpay.feature.home.presentation.components.WalletHistory
import com.profpay.feature.settings.presentation.main.SettingsScreen
import com.profpay.feature.settings.presentation.main.ThemeViewModel
import com.profpay.feature.settings.presentation.model.ProfileState
import com.profpay.feature.settings.presentation.model.SettingsTheme
import com.profpay.feature.settings.presentation.security.devices.notices.LoginWarningContent
import com.profpay.feature.transfer.presentation.send.SendForm
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.navigation.homeConnection
import com.profpay.wallet.presentation.navigation.settingsFrame
import com.profpay.wallet.presentation.startup.WalletAppTheme
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.screens.settings.TestSettingsSecurityRoute
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WalletDesignTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lightWallet() = checkWallet(dark = false)

    @Test
    fun darkWallet() = checkWallet(dark = true)

    private fun checkWallet(dark: Boolean) {
        val today = LocalDate.now()
        val days = (0L..3L).map { today.minusDays(it) }
        val groups = days.mapIndexed { day, date ->
            listOf(
                transaction(day * 3 + 1L, date, TransactionType.RECEIVE, "USDT", 250),
                transaction(day * 3 + 2L, date, TransactionType.SEND, "TRX", 80),
                transaction(day * 3 + 3L, date, TransactionType.BETWEEN_YOURSELF, "USDT", 32L + day),
            )
        }
        var opened = ""
        var refreshes = 0
        val theme = if (dark) "dark" else "light"
        var darkTheme by mutableStateOf(dark)
        val syncStatus = WalletHistoryStatus(balances = SyncFreshness(groups.first().first().timestamp))

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, darkTheme) {
                val pages = remember(groups) { flowOf(PagingData.from(groups.flatten())) }
                val tokens = listOf(
                    TokenLocal(addressId = 1, tokenName = "TRX", balance = BigInteger.valueOf(450_000_000)),
                    TokenLocal(addressId = 2, tokenName = "USDT", balance = BigInteger.valueOf(1_158_600_000)),
                )
                val portfolio = WalletPortfolio(
                    walletName = "Кошелёк 1",
                    tokens = tokens,
                    rate = BigDecimal("0.28"),
                    changes = mapOf("TRX" to 1.84, "USDT" to 0.02),
                    totalBalance = BigInteger.valueOf(1_284_600_000),
                    change24h = 0.19,
                )

                Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.Profile) { opened = it.title } }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        HomeContent(
                            connection = homeConnection(),
                            pagerState = rememberPagerState { 2 },
                            state = HomeUiState(
                                walletId = 1,
                                portfolio = portfolio,
                                recentTransactions = groups.first(),
                                syncStatus = syncStatus,
                            ),
                            historyPages = pages,
                            onRefresh = {
                                refreshes++
                                true
                            },
                            onSend = { addressId, token -> opened = "$addressId:$token" },
                            onWallets = { opened = "wallet" },
                            onSystemTrx = { opened = "system" },
                            onTokenClick = { opened = it },
                            onTransactionClick = { opened = it.toString() },
                        )
                    }
                }
            }
        }

        fun assertSameLayoutInBothThemes() {
            if (!dark) return

            val darkLayout = textLayout()
            compose.runOnIdle { darkTheme = false }
            assertEquals(textLayout(), darkLayout)
            compose.runOnIdle { darkTheme = true }
        }

        compose.onNodeWithText("Общий баланс").performScrollTo().assertIsDisplayed()
        capture("home-$theme")
        assertSameLayoutInBothThemes()

        compose.onNodeWithText("Общий баланс").performTouchInput {
            down(center)
            moveBy(Offset(0f, 148.dp.toPx()), delayMillis = 180)
            up()
        }
        compose.runOnIdle { assertEquals(1, refreshes) }

        compose.onNodeWithText("Кошелёк 1").performClick()
        compose.runOnIdle { assertEquals("wallet", opened) }

        compose.onNodeWithText("Отправить").performClick()
        compose.onNodeWithText("Выберите актив").assertIsDisplayed()

        val trx = compose.onNode(hasText("450 TRX") and hasAnyAncestor(isPopup()))
        val usdt = compose.onNode(hasText("1\u00A0158,6 USDT") and hasAnyAncestor(isPopup()))
        trx.assertIsDisplayed()
        usdt.assertIsDisplayed()
        compose.onNodeWithText("≈ 126,00 $").assertIsDisplayed()
        compose.onNodeWithText("≈ 1\u00A0158,60 $").assertIsDisplayed()

        captureSendAssetSheet(compose.activity, "assets-$theme")
        assertSameLayoutInBothThemes()

        if (dark) usdt.performClick() else trx.performClick()
        compose.onNodeWithText("Выберите актив").assertDoesNotExist()
        compose.runOnIdle { assertEquals(if (dark) "2:USDT" else "1:TRX", opened) }

        compose.onNodeWithText("Системный TRX").performClick()
        compose.runOnIdle { assertEquals("system", opened) }

        compose.onNodeWithText("TRX").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("TRX", opened) }
        compose.onNodeWithText("USDT").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("USDT", opened) }

        compose.onNodeWithText("Получено").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("1", opened) }

        compose.onNodeWithContentDescription("Скрыть баланс").performScrollTo().performClick()
        compose.onNodeWithText("450 TRX").assertDoesNotExist()
        compose.onNodeWithText("+250 USDT").assertDoesNotExist()

        compose.onNodeWithContentDescription("Показать баланс").performClick()
        compose.onNodeWithText("450 TRX").performScrollTo().assertIsDisplayed()

        compose
            .onNodeWithText("Все")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithText("История операций").assertIsDisplayed()
        compose.onNodeWithText("TRON").assertIsDisplayed()

        capture("history-$theme")
        assertSameLayoutInBothThemes()

        compose.onAllNodesWithText("+250 USDT")[0].performClick()
        compose.runOnIdle { assertEquals("1", opened) }
        val history = compose.onNode(
            hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        val tab = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot
        assertTrue(history.fetchSemanticsNode().boundsInRoot.bottom >= tab.bottom)

        history.performScrollToIndex(groups.sumOf { it.size } - 1)
        val last = compose.onNodeWithText("35 USDT").assertIsDisplayed()
        assertTrue(last.fetchSemanticsNode().boundsInRoot.bottom < tab.top)
        last.performTouchInput { click() }
        compose.runOnIdle { assertEquals("12", opened) }

        compose.onNodeWithContentDescription("Назад").performClick()
        compose.onNodeWithText("Общий баланс").performScrollTo().assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("История операций").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, refreshes) }
        compose.onNodeWithContentDescription("Настройки").performClick()
        compose.runOnIdle { assertEquals("Настройки", opened) }
    }

    private fun textLayout() = compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .map { node ->
            val text = node.config[SemanticsProperties.Text].joinToString { it.text }
            text to node.boundsInRoot
        }

    @Test
    fun lightTransfer() = checkTransfer(dark = false)

    @Test
    fun darkTransfer() = checkTransfer(dark = true)

    private fun checkTransfer(dark: Boolean) {
        var next = 0
        var amount by mutableStateOf("")
        var recipient by mutableStateOf("")
        var valid by mutableStateOf(true)
        var balance by mutableStateOf(BigDecimal("2"))
        var darkTheme by mutableStateOf(dark)

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, darkTheme) {
                Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        CustomScaffoldWallet { bottom ->
                            SendForm(
                                token = TokenType.USDT,
                                balance = balance,
                                address = recipient,
                                amount = amount,
                                rate = BigDecimal.ZERO,
                                invalidAddress = false,
                                warning = null,
                                estimating = !valid,
                                commission = if (valid && amount.isNotEmpty()) BigDecimal("6.42") else null,
                                onAddressChange = { recipient = it },
                                onAmountChange = { amount = it },
                                onContinue = { next++ },
                                onBack = {},
                                bottomPadding = bottom.dp,
                            )
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Далее").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Вставить адрес").assertExists()
        capture(if (dark) "send-empty-dark" else "send-empty-light")

        compose.runOnIdle {
            recipient = "TQ6d2LpNJ5tgWv7UhaYcKBn4MEs9xeAbqR"
            amount = "1.50"
        }
        compose.onNodeWithText("75%").assertIsDisplayed()
        compose.onNodeWithText("6,42 TRX").assertExists()
        capture(if (dark) "send-dark" else "send-light")

        val layout = textLayout()
        compose.runOnIdle { darkTheme = !dark }
        assertEquals(layout, textLayout())
        compose.runOnIdle { darkTheme = dark }

        val nextButton = compose
            .onNodeWithText("Далее")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()
        val navigation = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot
        assertTrue(nextButton.fetchSemanticsNode().boundsInRoot.bottom < navigation.top)
        nextButton.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, next)
            valid = false
            balance = BigDecimal("1158.6")
        }

        compose.onNodeWithText("Расчёт комиссии…").assertExists()
        compose.onNodeWithText("Макс.").performScrollTo().performClick()
        compose.onNodeWithText("Далее").assertIsNotEnabled()
        compose.runOnIdle { assertEquals("1158.6", amount) }
        compose.onNodeWithContentDescription("Сумма перевода").performTextReplacement("20,123456")
        compose.runOnIdle { assertEquals("20.123456", amount) }

        compose.onNodeWithContentDescription("Очистить адрес").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Вставить адрес").assertExists()
        compose.onNodeWithContentDescription("Сумма перевода").performTextReplacement("")
        compose.runOnIdle {
            assertEquals("", recipient)
            assertEquals("", amount)
        }
        compose.onNodeWithText("Далее").assertIsNotEnabled()
    }

    @Test
    fun settingsSwitchThemeAndOpenSecurity() {
        val preferences = compose.activity.getSharedPreferences("wallet-theme-test", Context.MODE_PRIVATE)
        val repository = ThemeRepositoryImpl(preferences)
        val settingsTheme = ThemeViewModel(repository)
        compose.runOnIdle { settingsTheme.setTheme(SettingsTheme.LIGHT) }

        var security by mutableStateOf(false)
        var pinRequested = false
        var background = 0
        var barHeight = 0

        compose.setContent {
            val storedTheme by repository.themeValue.collectAsStateWithLifecycle()

            WalletAppTheme(compose.activity, storedTheme) {
                val color = MaterialTheme.colorScheme.background
                Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.Settings) {} }) { padding ->
                    val bottom = with(LocalDensity.current) { padding.calculateBottomPadding().roundToPx() }
                    SideEffect {
                        background = color.toArgb()
                        barHeight = bottom
                    }

                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        if (security) {
                            TestSettingsSecurityRoute(goToBack = { security = false }, goToLock = { pinRequested = true })
                        } else {
                            SettingsScreen(
                                currentTheme = SettingsTheme.fromStoredValue(storedTheme),
                                onThemeSelected = settingsTheme::setTheme,
                                onAccount = {},
                                onAml = {},
                                onNotifications = {},
                                onSecurity = { security = true },
                                profileState = ProfileState.Loading,
                                appNotifications = false,
                                telegramNotifications = false,
                                autoAml = true,
                                biometric = true,
                                frame = settingsFrame(),
                            )
                        }
                    }
                }
            }
        }

        capture("settings-light")
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val x = with(compose.density) { 4.dp.roundToPx() }
        val y = image.height - barHeight - x
        assertEquals(background, image.getPixel(x, y))
        val lightBackground = background

        compose.onNodeWithText("Тема").performClick()
        // Android держит слушателей SharedPreferences через слабые ссылки.
        Runtime.getRuntime().gc()
        compose.onNodeWithText("Тёмная").performClick()
        compose.onNodeWithText("Тёмная").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(SettingsTheme.DARK, SettingsTheme.fromStoredValue(ThemeRepositoryImpl(preferences).themeValue.value))
            assertEquals(SettingsTheme.DARK, SettingsTheme.fromStoredValue(repository.themeValue.value))
            assertNotEquals(lightBackground, background)
        }
        val darkBackground = background
        capture("settings-dark")

        compose.onNodeWithText("Безопасность").performScrollTo().performClick()
        compose.onNodeWithText("Сменить PIN", substring = true).performClick()
        compose.runOnIdle { assertEquals(true, pinRequested) }
        compose.onNodeWithContentDescription("Назад").performClick()

        compose.onNodeWithText("Тема").performClick()
        compose.onNodeWithText("Светлая").performClick()
        compose.runOnIdle { assertEquals(lightBackground, background) }

        compose.onNodeWithText("Тема").performClick()
        compose.onNodeWithText("Системная").performClick()
        compose.runOnIdle {
            val nightMode = compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            val expected = if (nightMode == Configuration.UI_MODE_NIGHT_YES) darkBackground else lightBackground
            assertEquals(SettingsTheme.SYSTEM, SettingsTheme.fromStoredValue(repository.themeValue.value))
            assertEquals(expected, background)
        }
    }

    @Test
    fun loginNoticesLeaveWalletLayoutAndActionsIntact() {
        val today = LocalDate.now()
        val receipts = listOf(
            transaction(1, today, TransactionType.RECEIVE, "USDT", 250),
            transaction(2, today, TransactionType.SEND, "TRX", 80),
            transaction(3, today, TransactionType.BETWEEN_YOURSELF, "USDT", 32),
        )
        val tokens = listOf(
            TokenLocal(addressId = 1, tokenName = "TRX", balance = BigInteger.valueOf(450_000_000)),
            TokenLocal(addressId = 2, tokenName = "USDT", balance = BigInteger.valueOf(1_158_600_000)),
        )
        val time = receipts.first().timestamp
        val request = PendingProfileDevice("request", "Samsung Galaxy S24", "203.0.113.42", "Россия", "Казань", time)
        val alert = LoginAlert("login", request.model, time, "wallet", city = request.city, country = request.country)
        val status = DeviceStatus(alert.wallet, emptyList(), listOf(alert), pendingDevices = listOf(request))
        var dark by mutableStateOf(false)
        var opened = ""

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        Box {
                            val pages = remember(receipts) { flowOf(PagingData.from(receipts)) }
                            HomeContent(
                                connection = homeConnection(),
                                pagerState = rememberPagerState { 2 },
                                state = HomeUiState(
                                    walletId = 1,
                                    portfolio = WalletPortfolio(
                                        walletName = "Кошелёк 1",
                                        tokens = tokens,
                                        rate = BigDecimal("0.28"),
                                        changes = mapOf("TRX" to 1.84, "USDT" to 0.02),
                                        totalBalance = BigInteger.valueOf(1_284_600_000),
                                        change24h = 0.19,
                                    ),
                                    recentTransactions = receipts,
                                    syncStatus = WalletHistoryStatus(balances = SyncFreshness(time)),
                                ),
                                historyPages = pages,
                                onRefresh = { false },
                                onSend = { _, _ -> opened = "send" },
                                onWallets = { opened = "wallet" },
                                onSystemTrx = { opened = "system" },
                                onTokenClick = { opened = it },
                                onTransactionClick = {},
                            )

                            LoginWarningContent(
                                status = status,
                                busy = false,
                                openDevices = {},
                                decideDevice = { _, _ -> error("Unexpected decision") },
                                acknowledge = { error("Unexpected read") },
                            )
                        }
                    }
                }
            }
        }

        fun captureRequest(theme: String) {
            compose.waitForIdle()

            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            automation.waitForIdle(400, 4_000)
            File(compose.activity.cacheDir, "wallet-route-$theme.png").outputStream().use {
                check(automation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }

        captureRequest("light")
        compose.runOnIdle { dark = true }
        captureRequest("dark")
        compose.onNodeWithContentDescription("Закрыть").performClick()

        val assets = compose.onNodeWithText("Активы")
        val bounds = assets.fetchSemanticsNode().boundsInRoot
        capture("wallet-capsule-dark")
        compose.runOnIdle { dark = false }
        capture("wallet-capsule-light")

        val notice = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion) and hasAnyDescendant(hasText("Вход выполнен"))
        val capsule = compose.onNode(notice).fetchSemanticsNode().boundsInRoot
        val send = compose.onNodeWithText("Отправить").fetchSemanticsNode().boundsInRoot
        assertTrue(capsule.bottom <= send.top)

        compose.onNodeWithText("Кошелёк 1").performClick()
        compose.runOnIdle { assertEquals("wallet", opened) }

        compose.onNodeWithContentDescription("Закрыть уведомление").performClick()
        compose.onNodeWithText("Вход выполнен").assertDoesNotExist()
        assertEquals(bounds, assets.fetchSemanticsNode().boundsInRoot)

        compose.onNodeWithText("Системный TRX").performClick()
        compose.runOnIdle { assertEquals("system", opened) }
    }

    @Test
    fun failedAndPendingReceiptsAreNotShownAsIncome() {
        val receipt = transaction(1, LocalDate.now(), TransactionType.RECEIVE, "USDT", 250)
        val rows = listOf(
            receipt.copy(statusCode = TransactionStatusCode.PENDING),
            receipt.copy(transactionId = 2, statusCode = TransactionStatusCode.FAILED),
        )

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                val pages = remember(rows) { flowOf(PagingData.from(rows)) }
                WalletHistory(pages.collectAsLazyPagingItems(), 1, BigDecimal.ZERO, hidden = false, onClick = {})
            }
        }

        compose.onNodeWithText("В обработке").assertIsDisplayed()
        compose.onNodeWithText("Ошибка").assertIsDisplayed()
        compose.onNodeWithText("Получено").assertDoesNotExist()
        compose.onNodeWithText("+250 USDT").assertDoesNotExist()
    }

    @Test
    fun switchingWalletClearsThePreviousHistoryBeforeTheNewPageArrives() {
        val today = LocalDate.now()
        val previous = transaction(1, today, TransactionType.RECEIVE, "USDT", 250)
        val current = transaction(2, today, TransactionType.RECEIVE, "USDT", 37).copy(walletId = 2L)
        var walletId by mutableStateOf(1L)
        var rows by mutableStateOf(listOf(previous))
        var opened: Long? = null

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                val pages = remember(rows) { flowOf(PagingData.from(rows)) }

                HomeContent(
                    connection = homeConnection(),
                    pagerState = rememberPagerState { 2 },
                    state = HomeUiState(
                        walletId = walletId,
                        portfolio = WalletPortfolio(walletName = "Кошелёк $walletId"),
                        recentTransactions = rows,
                    ),
                    historyPages = pages,
                    onRefresh = { false },
                    onSend = { _, _ -> },
                    onWallets = {},
                    onSystemTrx = {},
                    onTokenClick = {},
                    onTransactionClick = { opened = it },
                )
            }
        }

        compose.onNodeWithText("Все").performClick()
        compose.onNodeWithText("+250 USDT").assertIsDisplayed()

        compose.runOnIdle { walletId = 2L }
        compose.onNodeWithText("+250 USDT").assertDoesNotExist()
        compose.runOnIdle { rows = listOf(current) }

        compose.onNodeWithText("+37 USDT").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(current.transactionId, opened) }
    }

    private fun transaction(id: Long, date: LocalDate, type: TransactionType, token: String, units: Long) =
        TransactionSummary(
            walletId = 1,
            transactionId = id,
            txId = "preview-$id",
            senderAddress = "sender",
            receiverAddress = "recipient",
            tokenName = token,
            amount = BigInteger.valueOf(units * 1_000_000),
            timestamp = date
                .atTime(14 - ((id - 1) % 3).toInt(), 26)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli(),
            transactionDate = date.toString(),
            type = type,
            statusCode = TransactionStatusCode.SUCCESS,
            isProcessed = true,
        )

    private fun capture(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
