package com.profpay.wallet.presentation.ui.connection

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.HorizontalPagerWalletInfoFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletInfoCardInfoFeature
import com.profpay.wallet.presentation.ui.navigation.BottomBarTab
import com.profpay.wallet.presentation.ui.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger

class OfflineModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun prismKeepsLocalActionsAndRequiresNewTapAfterReconnection() {
        var state by mutableStateOf(ConnectionState(internet = false))
        var dark by mutableStateOf(false)
        var sends = 0
        var opened = 0
        var retries = 0
        val lastSync = WalletHistoryStatus(lastSuccessAt = System.currentTimeMillis())
        val tokens = listOf(
            TokenLocal(addressId = 1, tokenName = "TRX", balance = BigInteger.valueOf(3_190_174)),
            TokenLocal(addressId = 1, tokenName = "USDT", balance = BigInteger.valueOf(3_750_000)),
        )

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(state, { retries++ }) {
                    Surface {
                        Box(Modifier.fillMaxSize()) {
                            HorizontalPagerWalletInfoFeature(
                                pagerState = rememberPagerState { 2 },
                                walletName = "Wallet 1",
                                tokens = tokens,
                                changes = emptyMap(),
                                rate = BigDecimal("0.28"),
                                transactions = emptyList(),
                                hidden = false,
                                refreshing = false,
                                onRefresh = { false },
                                onWalletClick = {},
                                onBack = {},
                                onShowHistory = {},
                                onTokenClick = {},
                                onTransactionClick = {},
                            ) {
                                WalletInfoCardInfoFeature(lastSync, BigInteger.valueOf(4_640_000), 0.0, { sends++ }, { opened++ })
                            }
                            Box(Modifier.align(Alignment.BottomCenter)) {
                                WalletBottomBar(BottomBarTab.Profile) {}
                            }
                        }
                    }
                }
            }
        }

        compose.onNodeWithText("Данные на ", substring = true).assertIsDisplayed()
        capture("light")

        compose.runOnIdle { dark = true }
        compose.onNodeWithText("Офлайн").assertIsDisplayed()
        capture("dark")

        compose.onNodeWithText("Системный TRX").performClick()
        compose.onNodeWithText("Отправить").performClick()
        compose.onNodeWithText("Нет интернета").assertIsDisplayed()

        compose.onNodeWithText("Проверить связь").performClick()
        compose.runOnIdle {
            assertEquals(1, opened)
            assertEquals(1, retries)

            state = ConnectionState()
        }

        compose.onNodeWithText("Офлайн").assertDoesNotExist()
        compose.onNodeWithText("Связь восстановлена").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, sends) }

        compose.onNodeWithText("Отправить").performClick()
        compose.runOnIdle { assertEquals(1, sends) }
    }

    @Test
    fun capsuleChangesCauseWithoutLosingFormOrBackAction() {
        var state by mutableStateOf(ConnectionState())
        var back = 0
        var retries = 0
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, state.tronUnavailable) {
                ConnectionHost(state, { retries++ }) {
                    Column(Modifier.fillMaxSize().walletBackdrop()) {
                        CustomTopAppBar("Кошельки", goToBack = { back++ })
                        var text by remember { mutableStateOf("") }
                        TextField(text, { text = it }, label = { Text("Название") })
                    }
                }
            }
        }

        compose.onNodeWithText("Название").performTextInput("Wallet 2")

        compose.runOnIdle { state = ConnectionState(serverUnavailable = true) }
        compose.onNodeWithText("Нет связи").performClick()
        compose.onNodeWithText("Сервер ProfPay недоступен").assertIsDisplayed()
        compose.onNodeWithText("Проверить связь").performClick()

        compose.runOnIdle { state = ConnectionState(tronUnavailable = true) }
        compose.onNodeWithText("TRON").performClick()
        compose.onNodeWithText("Нет связи с нодой TRON").assertIsDisplayed()
        compose.runOnIdle { state = ConnectionState() }
        compose.onNodeWithText("Нет связи с нодой TRON").assertDoesNotExist()
        compose.onNodeWithText("Wallet 2").assertIsDisplayed()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.runOnIdle {
            assertEquals(1, back)
            assertEquals(1, retries)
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
