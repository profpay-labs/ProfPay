package com.profpay.wallet.presentation.ui.connection

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.transfer.model.SyncFreshness
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.feature.home.presentation.HomeContent
import com.profpay.feature.home.presentation.HomeUiState
import com.profpay.feature.home.presentation.WalletPortfolio
import com.profpay.feature.onboarding.presentation.components.LocalOnboardingConnection
import com.profpay.wallet.presentation.connection.ConnectionHost
import com.profpay.wallet.presentation.connection.ProvideOnboardingConnection
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.navigation.homeConnection
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OfflineModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun prismKeepsLocalActionsAndRequiresNewTapAfterReconnection() {
        var state by mutableStateOf(ConnectionState(internet = false))
        var dark by mutableStateOf(false)
        var sends = 0
        var opened = 0
        var retries = 0
        var balanceRefreshes = 0
        val lastSync = WalletHistoryStatus(balances = SyncFreshness(System.currentTimeMillis()))
        val tokens = listOf(
            TokenLocal(addressId = 1, tokenName = "TRX", balance = BigInteger.valueOf(3_190_174)),
            TokenLocal(addressId = 1, tokenName = "USDT", balance = BigInteger.valueOf(3_750_000)),
        )

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(state, { retries++ }) {
                    Surface {
                        Box(Modifier.fillMaxSize()) {
                            val pages = remember { flowOf(PagingData.empty<TransactionSummary>()) }

                            HomeContent(
                                connection = homeConnection(),
                                pagerState = rememberPagerState { 2 },
                                state = HomeUiState(
                                    walletId = 1,
                                    portfolio = WalletPortfolio(
                                        walletName = "Wallet 1",
                                        tokens = tokens,
                                        rate = BigDecimal("0.28"),
                                        totalBalance = BigInteger.valueOf(4_640_000),
                                        change24h = 0.0,
                                    ),
                                    syncStatus = lastSync,
                                ),
                                historyPages = pages,
                                onRefresh = {
                                    balanceRefreshes++
                                    true
                                },
                                onSend = { _, _ -> sends++ },
                                onWallets = {},
                                onSystemTrx = { opened++ },
                                onTokenClick = {},
                                onTransactionClick = {},
                            )
                            Box(Modifier.align(Alignment.BottomCenter)) {
                                WalletBottomBar(BottomBarTab.Profile) {}
                            }
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Балансы · ", substring = true).assertIsDisplayed()
        capture("light")

        compose.runOnIdle { dark = true }
        compose.onNodeWithText("Офлайн").assertIsDisplayed()
        capture("dark")

        pullToRefresh()
        compose.runOnIdle {
            assertEquals(1, retries)
            assertEquals(0, balanceRefreshes)
        }

        compose.onNodeWithText("Системный TRX").performClick()
        compose.onNodeWithText("Отправить").performClick()
        compose.onNodeWithText("Нет интернета").assertIsDisplayed()

        compose.onNodeWithText("Проверить связь").performClick()
        compose.runOnIdle {
            assertEquals(1, opened)
            assertEquals(2, retries)

            state = ConnectionState()
        }

        compose.onNodeWithText("Офлайн").assertDoesNotExist()
        compose.onNodeWithText("Связь восстановлена").assertIsDisplayed()
        compose.onNodeWithText("Выберите актив").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, sends) }

        pullToRefresh()
        compose.runOnIdle {
            assertEquals(2, retries)
            assertEquals(1, balanceRefreshes)
        }

        compose.onNodeWithText("Отправить").performClick()
        compose.onNodeWithText("Выберите актив").assertIsDisplayed()
        compose.onNode(hasText("3,190174 TRX") and hasAnyAncestor(isPopup())).performClick()
        compose.runOnIdle { assertEquals(1, sends) }
    }

    @Test
    fun onboardingRetryUsesTheCurrentCallbackAndRequiresANewActionAfterReconnection() {
        var state by mutableStateOf(ConnectionState(internet = false))
        var previousRetries = 0
        var currentRetries = 0
        var actions = 0
        var retry by mutableStateOf<() -> Unit>({ previousRetries++ })

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                ConnectionHost(state, onRetry = retry) {
                    ProvideOnboardingConnection {
                        val connection = LocalOnboardingConnection.current
                        Button(onClick = { connection.whenOnline { actions++ } }) {
                            Text("Продолжить восстановление")
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Продолжить восстановление").performClick()
        compose.onNodeWithText("Нет интернета").assertIsDisplayed()

        compose.runOnIdle { retry = { currentRetries++ } }
        compose.onNodeWithText("Проверить связь").performClick()
        compose.runOnIdle {
            assertEquals(0, previousRetries)
            assertEquals(1, currentRetries)
            assertEquals(0, actions)
            state = ConnectionState()
        }

        compose.onNodeWithText("Связь восстановлена").assertIsDisplayed()
        compose.onNodeWithText("Продолжить восстановление").performClick()
        compose.runOnIdle { assertEquals(1, actions) }
    }

    @Test
    fun reconnectingKeepsTheDraftAndBackAction() {
        var state by mutableStateOf(ConnectionState())
        var dark by mutableStateOf(false)
        var back = 0
        var retries = 0
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(state, { retries++ }) {
                    CustomScaffoldWallet {
                        CustomTopAppBar("Кошельки", goToBack = { back++ })
                        var text by remember { mutableStateOf("") }
                        TextField(text, { text = it }, label = { Text("Название") })
                    }
                }
            }
        }

        compose.onNodeWithText("Название").performTextInput("Wallet 2")

        compose.runOnIdle { state = ConnectionState(internet = false) }
        compose.onNodeWithText("Офлайн").assertIsDisplayed()
        capture("nested-light")

        compose.runOnIdle { dark = true }
        compose.onNodeWithText("Wallet 2").assertIsDisplayed()
        compose.onNodeWithText("Офлайн").assertIsDisplayed()
        capture("nested-dark")

        compose.onNodeWithText("Офлайн").performClick()
        compose.onNodeWithText("Нет интернета").assertIsDisplayed()
        compose.onNodeWithText("Проверить связь").performClick()

        compose.runOnIdle { state = ConnectionState() }
        compose.onNodeWithText("Офлайн").assertDoesNotExist()
        compose.onNodeWithText("Wallet 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.runOnIdle {
            assertEquals(1, back)
            assertEquals(1, retries)
        }
    }

    private fun pullToRefresh() {
        compose.onNodeWithText("Общий баланс").performTouchInput {
            down(center)
            moveBy(Offset(0f, 150.dp.toPx()))
            up()
        }
    }

    private fun capture(theme: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "offline-$theme.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
