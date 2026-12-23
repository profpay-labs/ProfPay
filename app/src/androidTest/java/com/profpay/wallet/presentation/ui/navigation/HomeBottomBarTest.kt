package com.profpay.wallet.presentation.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import com.profpay.feature.contract.presentation.navigation.SmartContractList
import com.profpay.feature.settings.presentation.navigation.SettingsHome
import com.profpay.feature.settings.presentation.navigation.SettingsSecurity
import com.profpay.feature.transfer.presentation.navigation.TransactionDetails
import com.profpay.feature.wallet.presentation.navigation.WalletSots
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.HomeBottomBar
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

class HomeBottomBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var controller: NavHostController

    @Test
    fun tappingWalletAgainKeepsTheScreenAndItsColorThroughoutTheTransition() {
        showTabs()
        val wallet = compose.runOnIdle { controller.currentBackStackEntry }
        val originalColor = centerColor()

        compose.mainClock.autoAdvance = false
        try {
            tab(BottomBarTab.Profile).performTouchInput { click() }
            repeat(5) {
                compose.mainClock.advanceTimeBy(64)
                assertEquals(originalColor, centerColor())
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }

        compose.runOnIdle { assertSame(wallet, controller.currentBackStackEntry) }
    }

    @Test
    fun reselectingTabsReturnsToTheirExistingRootWithoutReplacingIt() {
        showTabs(dark = true)

        for (item in listOf(BottomBarTab.Profile, BottomBarTab.Settings, BottomBarTab.SmartContracts)) {
            tab(item).performClick()
            val root = compose.runOnIdle { controller.currentBackStackEntry }

            when (item) {
                BottomBarTab.Profile -> compose.runOnIdle { controller.navigate(WalletSots) }
                BottomBarTab.Settings -> compose.runOnIdle { controller.navigate(SettingsSecurity) }
                BottomBarTab.SmartContracts -> Unit
            }

            repeat(3) {
                tab(item).performClick()
                compose.runOnIdle { assertSame(root, controller.currentBackStackEntry) }
            }
        }
    }

    @Test
    fun tappingWalletFromHistoryReturnsToBalanceWithoutReplacingTheWallet() {
        showTabs()
        val wallet = compose.runOnIdle { controller.currentBackStackEntry }

        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("История").assertIsDisplayed()
        tab(BottomBarTab.Profile).performClick()
        compose.onNodeWithText("Баланс").assertIsDisplayed()
        compose.runOnIdle { assertSame(wallet, controller.currentBackStackEntry) }
    }

    @Test
    fun leavingTransactionDetailsViaTheTabShowsBalanceWhileBackKeepsHistory() {
        showTabs()
        val wallet = compose.runOnIdle { controller.currentBackStackEntry }

        compose.onRoot().performTouchInput { swipeLeft() }
        compose.onNodeWithText("История").assertIsDisplayed()
        compose.runOnIdle { controller.navigate(TransactionDetails()) }
        compose.onNodeWithText("Операция").assertIsDisplayed()
        compose.runOnIdle { controller.popBackStack() }
        compose.onNodeWithText("История").assertIsDisplayed()

        compose.runOnIdle { controller.navigate(TransactionDetails()) }
        compose.onNodeWithText("Операция").assertIsDisplayed()
        tab(BottomBarTab.Profile).performClick()
        compose.onNodeWithText("Баланс").assertIsDisplayed()
        compose.runOnIdle { assertSame(wallet, controller.currentBackStackEntry) }
    }

    private fun tab(tab: BottomBarTab) = compose.onNodeWithContentDescription(tab.title)

    private fun centerColor(): Int {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        return image.getPixel(image.width / 2, image.height / 2)
    }

    private fun showTabs(dark: Boolean = false) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val nav = rememberNavController()
                val pager = rememberPagerState { 2 }
                controller = nav

                Scaffold(bottomBar = { HomeBottomBar(nav, pager) }) { padding ->
                    NavHost(nav, startDestination = Route.Wallet, modifier = Modifier.padding(padding)) {
                        navigation<Route.Wallet>(startDestination = Route.WalletDetails) {
                            composable<Route.WalletDetails> {
                                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                                    Box(Modifier.fillMaxSize().background(Color(0xFF1943C3))) {
                                        Text(if (page == 0) "Баланс" else "История")
                                    }
                                }
                            }
                            composable<WalletSots> { Text("Соты") }
                            composable<TransactionDetails> { Text("Операция") }
                        }

                        navigation<Route.SettingsGraph>(startDestination = SettingsHome) {
                            composable<SettingsHome> { Text("Профиль") }
                            composable<SettingsSecurity> { Text("Безопасность") }
                        }

                        composable<SmartContractList> { Text("Контракты") }
                    }
                }
            }
        }
    }
}
