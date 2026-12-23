package com.profpay.wallet.notification

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.Tron
import com.profpay.data.transfer.repository.NotificationRepository
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.domain.contract.model.UserTier
import com.profpay.domain.contract.repository.DealsRepository
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.feature.contract.presentation.navigation.contractDestinations
import com.profpay.feature.contract.presentation.overview.GetSmartContractViewModel
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.navigation.navigateToNotification
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class ContractNotificationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun notificationWaitsForUnlockAndReopensTheExactDealInLightTheme() = checkNotifications(dark = false)

    @Test
    fun notificationWaitsForUnlockAndReopensTheExactDealInDarkTheme() = checkNotifications(dark = true)

    private fun checkNotifications(dark: Boolean) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = deal(id = 19L, sellerTelegramId = 7_000_019L)
        val second = deal(id = 24L, sellerTelegramId = 7_000_024L)
        val rows = MutableStateFlow(listOf(first))
        val repository = object : DealsRepository {
            override val deals = rows

            override suspend fun refresh(): Result<Unit> = Result.success(Unit)
        }
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            runBlocking {
                database.getWalletSyncDao().claim(ShownNotification("deal:19:updated"))
                database.getWalletSyncDao().claim(ShownNotification("deal:24:updated"))
                database.getWalletSyncDao().claim(ShownNotification("contract:overview"))
            }

            val lock = AppLockManager(mock())
            val notifications = NotificationOpenViewModel(NotificationRepository(database), lock)
            val network = NetworkMonitor(context)
            val tron = Tron(mock(), mock(), mock(), mock(), mock(), mock(), mock())
            val contracts = mock<SmartContractLocalRepository>()
            val profile = mock<AppStateRepository>()
            Mockito.`when`(contracts.observe()).thenReturn(flowOf(null))
            Mockito.`when`(profile.observeAppState()).thenReturn(flowOf(AppState.Registered(7, "fixture", 1)))

            lateinit var controller: NavHostController

            compose.setContent {
                WalletNavigationBottomBarTheme(compose.activity, dark) {
                    val nav = rememberNavController()
                    controller = nav

                    LaunchedEffect(nav) {
                        // После чтения Room колбэк навигации должен остаться на главном потоке.
                        withContext(Dispatchers.Main.immediate) {
                            notifications.openWhenUnlocked { nav.navigateToNotification(it) }
                        }
                    }

                    Scaffold(bottomBar = { WalletBottomBar(BottomBarTab.SmartContracts) {} }) { padding ->
                        CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                            NavHost(nav, startDestination = Route.WalletDetails) {
                                composable<Route.WalletDetails> { Text("Тестовый кошелёк") }

                                contractDestinations(onSystemTrx = {}, viewModel = {
                                    viewModel {
                                        GetSmartContractViewModel(
                                            dealsRepository = repository,
                                            deployment = mock(),
                                            dealOperations = mock(),
                                            addressLocalRepository = mock(),
                                            smartContractLocalRepository = contracts,
                                            walletProfiles = mock(),
                                            tron = tron,
                                            ioDispatcher = Dispatchers.IO,
                                            network = network,
                                            appState = profile,
                                        )
                                    }
                                })
                            }
                        }
                    }
                }
            }

            compose.runOnIdle { tap(notifications, lock, "deal:${second.dealId}:updated") }
            compose.onNodeWithText("Тестовый кошелёк").assertIsDisplayed()
            compose.runOnIdle { lock.unlock() }
            compose.waitUntil(5_000) { compose.onNodeWithText("Смарт-контракты").isDisplayed() }
            compose.onNodeWithText("Детали сделки").assertDoesNotExist()

            compose.runOnIdle { rows.value = listOf(first, second) }
            checkOpenDeal(second)
            val entry = compose.runOnIdle { controller.currentBackStackEntry }

            compose.runOnIdle { tap(notifications, lock, "deal:${first.dealId}:updated") }
            checkOpenDeal(first)

            compose.onNodeWithContentDescription("Закрыть детали").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Детали сделки").fetchSemanticsNodes().isEmpty() }
            compose.runOnIdle { tap(notifications, lock, "deal:${first.dealId}:updated") }
            checkOpenDeal(first)
            compose.runOnIdle { assertSame(entry, controller.currentBackStackEntry) }

            compose.runOnIdle { tap(notifications, lock, "contract:overview") }
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Детали сделки").fetchSemanticsNodes().isEmpty() }
        } finally {
            database.close()
        }
    }

    private fun tap(notifications: NotificationOpenViewModel, lock: AppLockManager, key: String) {
        val intent = Intent(NotificationUtils.OPEN_EVENT)
            .putExtra(NotificationUtils.EVENT_KEY, key)
        notifications.accept(intent, privateMode = false, requirePin = lock::lock)
    }

    private fun checkOpenDeal(deal: Deal) {
        val id = deal.seller.telegramId.toString()
        compose.waitUntil(5_000) { compose.onAllNodesWithText(id).fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Детали сделки").assertIsDisplayed()
    }

    private fun deal(id: Long, sellerTelegramId: Long): Deal {
        val tier = UserTier("Standard", "standard", 1)
        val buyer = DealParticipant(7, 101, "buyer", "buyer-address", tier)
        val seller = DealParticipant(id, sellerTelegramId, "seller$id", "seller-address-$id", tier)

        return Deal(id, 0, 5, "contract-address", 100, buyer, seller, emptyList(), null, null)
    }

    private inline fun <reified T : Any> mock(): T = Mockito.mock(T::class.java)
}
