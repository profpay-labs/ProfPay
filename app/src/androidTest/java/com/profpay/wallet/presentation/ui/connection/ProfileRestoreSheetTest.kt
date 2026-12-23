package com.profpay.wallet.presentation.ui.connection

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.paging.PagingData
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.user.model.ProfileRestoreState
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.feature.home.presentation.HomeContent
import com.profpay.feature.home.presentation.HomeUiState
import com.profpay.feature.home.presentation.WalletPortfolio
import com.profpay.wallet.presentation.connection.ConnectionHost
import com.profpay.wallet.presentation.navigation.homeConnection
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProfileRestoreSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf<ProfileRestoreState?>(ProfileRestoreState.Restoring)
    private var dark by mutableStateOf(false)
    private var retries = 0
    private var sends = 0

    @Test
    fun openSheetFollowsAllPhasesInLightTheme() = checkPhases(false)

    @Test
    fun openSheetFollowsAllPhasesInDarkTheme() = checkPhases(true)

    private fun checkPhases(night: Boolean) {
        dark = night
        show()
        compose.onNodeWithText("Профиль").performClick()
        checkSheet("Восстанавливаем профиль")
        compose.onNodeWithText("К кошельку").performClick()
        compose.onNodeWithText("Сид-фраза не нужна").assertDoesNotExist()

        compose.runOnIdle { state = ProfileRestoreState.Offline }
        compose.onNodeWithText("Офлайн").performClick()
        checkSheet("Нет интернета")
        compose.onNodeWithText("Проверить связь").performClick()
        compose.onNodeWithText("Интернет пока недоступен", substring = true).assertIsDisplayed()

        compose.runOnIdle { state = ProfileRestoreState.Restoring }
        compose.onNodeWithText("Восстанавливаем профиль").assertIsDisplayed()
        compose.runOnIdle { state = ProfileRestoreState.Failed }
        checkSheet("Не удалось восстановить профиль")
        compose.onNodeWithText("Повторить").performClick()
        compose.onNodeWithText("Восстанавливаем профиль").assertIsDisplayed()

        compose.runOnIdle { state = ProfileRestoreState.Restored }
        checkSheet("Профиль восстановлен")
        compose.onNodeWithText("Связь восстановлена").assertDoesNotExist()
        compose.onNodeWithText("Открыть кошелёк").performClick()
        compose.onNodeWithText("Сид-фраза не нужна").assertDoesNotExist()
        compose.onNodeWithText("Профиль").assertDoesNotExist()
        compose.runOnIdle { assertEquals(2, retries) }
    }

    @Test
    fun completionAfterDismissalDoesNotReopenSheetOrSend() {
        show()
        compose.onNodeWithText("Отправить").performClick()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle { state = ProfileRestoreState.Restored }
        compose.onNodeWithText("Сид-фраза не нужна").assertDoesNotExist()
        compose.onNodeWithText("Профиль восстановлен").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, sends) }
        compose.onNodeWithText("Выберите актив").assertDoesNotExist()
        compose.onNodeWithText("Отправить").performClick()
        compose.onNodeWithText("Выберите актив").assertIsDisplayed()
        compose.onNode(hasText("3,190174 TRX") and hasAnyAncestor(isPopup())).performClick()
        compose.runOnIdle { assertEquals(1, sends) }
    }

    @Test
    fun profileSuccessDoesNotHideLossOfInternet() {
        state = ProfileRestoreState.Failed
        var internet by mutableStateOf(true)
        show(nested = true, connected = { internet })
        compose.onNodeWithText("Профиль").performClick()
        compose.onNodeWithText("Повторить").performClick()
        compose.runOnIdle {
            internet = false
            state = ProfileRestoreState.Restored
        }
        compose.onNodeWithText("Открыть кошелёк").performClick()
        compose.onNodeWithText("Офлайн").performClick()
        compose.onNodeWithText("Нет интернета").assertIsDisplayed()
    }

    @Test
    fun nestedCapsulePreservesDraftAndClosesWhenSessionLocks() {
        state = ProfileRestoreState.Failed
        show(nested = true)
        compose.onNodeWithText("Название").performTextInput("Wallet 2")
        compose.onNodeWithText("Профиль").performClick()
        compose.onNodeWithText("Повторить").assertIsDisplayed()
        compose.runOnIdle { state = null }
        compose.onNodeWithText("Повторить").assertDoesNotExist()
        compose.runOnIdle { state = ProfileRestoreState.Restoring }
        compose.onNodeWithText("Восстанавливаем профиль").assertDoesNotExist()
        compose.onNodeWithText("Wallet 2").assertIsDisplayed()
    }

    private fun show(nested: Boolean = false, connected: () -> Boolean = { true }) {
        compose.setContent {
            val connection = ConnectionState(
                internet = connected() && state != ProfileRestoreState.Offline,
                profilePending = state != ProfileRestoreState.Restored,
            )

            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(
                    state = connection,
                    profileRestore = state,
                    onRetry = {
                        retries++
                        if (state == ProfileRestoreState.Failed) state = ProfileRestoreState.Restoring
                    },
                ) {
                    if (nested) {
                        Column(Modifier.fillMaxSize().walletBackdrop()) {
                            CustomTopAppBar("Кошельки", goToBack = {})
                            var name by remember { mutableStateOf("") }
                            TextField(name, { name = it }, label = { Text("Название") })
                        }
                    } else {
                        val pages = remember { flowOf(PagingData.empty<TransactionSummary>()) }

                        HomeContent(
                            connection = homeConnection(),
                            pagerState = rememberPagerState { 2 },
                            state = HomeUiState(
                                walletId = 1,
                                portfolio = WalletPortfolio(
                                    walletName = "Wallet 1",
                                    tokens = listOf(
                                        TokenLocal(addressId = 1, tokenName = "TRX", balance = BigInteger.valueOf(3_190_174)),
                                        TokenLocal(addressId = 1, tokenName = "USDT", balance = BigInteger.valueOf(3_750_000)),
                                    ),
                                    rate = BigDecimal("0.28"),
                                    totalBalance = BigInteger.valueOf(4_640_000),
                                ),
                            ),
                            historyPages = pages,
                            onRefresh = { false },
                            onSend = { _, _ -> sends++ },
                            onWallets = {},
                            onSystemTrx = {},
                            onTokenClick = {},
                            onTransactionClick = {},
                        )
                    }
                }
            }
        }
    }

    private fun checkSheet(title: String) {
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.onNodeWithText("Сид-фраза не нужна").assertIsDisplayed()
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val theme = if (dark) "dark" else "light"
        File(compose.activity.cacheDir, "profile-$theme-$state.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
