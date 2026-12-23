package com.profpay.wallet.presentation.ui.navigation

import android.content.Context
import androidx.compose.foundation.pager.PagerState
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.transfer.presentation.navigation.TransactionDetails
import com.profpay.feature.transfer.presentation.navigation.WalletSend
import com.profpay.feature.wallet.presentation.navigation.CentralAddressTransactionHistory
import com.profpay.feature.wallet.presentation.navigation.WalletAddress
import com.profpay.feature.wallet.presentation.navigation.WalletArchivedCells
import com.profpay.feature.wallet.presentation.navigation.WalletReceive
import com.profpay.wallet.notification.NotificationTarget
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.navigateToNotification
import com.profpay.wallet.presentation.navigation.walletTabNavGraph
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletNavigationCompatibilityTest {
    @Test
    fun restoresTheOldCellAndArchiveRoutesAndTheSelectedAsset() = onMain {
        val previous = legacyController()
        previous.navigate(LegacyRoute.WalletSots)
        val cells = previous.currentDestination?.route
        previous.navigate(LegacyRoute.WalletArchivalSots)
        val archive = previous.currentDestination?.route
        previous.navigate(LegacyRoute.WalletArchivedCells("TRX"))
        previous.navigate(LegacyRoute.WalletAddress("fixture-address", "TRX"))

        val current = restore(previous)
        assertEquals(WalletAddress("fixture-address", "TRX"), current.currentBackStackEntry?.toRoute<WalletAddress>())
        assertTrue(current.popBackStack())
        assertEquals(WalletArchivedCells("TRX"), current.currentBackStackEntry?.toRoute<WalletArchivedCells>())
        assertTrue(current.popBackStack())
        assertEquals(archive, current.currentDestination?.route)
        assertTrue(current.popBackStack())
        assertEquals(cells, current.currentDestination?.route)
    }

    @Test
    fun restoresSendAndReceiveWithTheOriginalCellAndAsset() = onMain {
        val previous = legacyController()
        previous.navigate(LegacyRoute.WalletReceive(17, "USDT"))
        previous.navigate(LegacyRoute.WalletSend(17, "USDT"))

        val current = restore(previous)
        assertEquals(WalletSend(17, "USDT"), current.currentBackStackEntry?.toRoute<WalletSend>())
        assertTrue(current.popBackStack())
        assertEquals(WalletReceive(17, "USDT"), current.currentBackStackEntry?.toRoute<WalletReceive>())
    }

    @Test
    fun restoredDetailsAreReplacedByTheExactNotificationTarget() = onMain {
        val previous = legacyController()
        previous.navigate(LegacyRoute.WalletAddress("fixture-address", "TRX"))
        previous.navigate(LegacyRoute.TransactionDetails(41, true))

        val current = restore(previous)
        val restored = checkNotNull(current.currentBackStackEntry)
        assertEquals(TransactionDetails(41, true), restored.toRoute<TransactionDetails>())

        current.navigateToNotification(NotificationTarget.Transfer(42, focusAml = false))
        val replacement = checkNotNull(current.currentBackStackEntry)
        assertEquals(TransactionDetails(42, false), replacement.toRoute<TransactionDetails>())
        assertNotEquals(restored.id, replacement.id)

        assertTrue(current.popBackStack())
        assertEquals(WalletAddress("fixture-address", "TRX"), current.currentBackStackEntry?.toRoute<WalletAddress>())
    }

    @Test
    fun restoresSystemTrxHistoryAndUpdatesItsSelectedOperationFromPush() = onMain {
        val previous = legacyController()
        previous.navigate(LegacyRoute.CentralAddressTransactionHistory(71))

        val current = restore(previous)
        val restored = current.currentBackStackEntry?.toRoute<CentralAddressTransactionHistory>()
        assertEquals(CentralAddressTransactionHistory(71), restored)

        current.navigateToNotification(NotificationTarget.SystemTrxTransfer(72))
        assertEquals(
            CentralAddressTransactionHistory(72),
            current.currentBackStackEntry?.toRoute<CentralAddressTransactionHistory>(),
        )
    }

    private fun legacyController(): NavHostController {
        val previous = controller()

        previous.graph = previous.createGraph(startDestination = LegacyRoute.Wallet) {
            navigation<LegacyRoute.Wallet>(startDestination = LegacyRoute.WalletDetails) {
                composable<LegacyRoute.WalletDetails> {}
                composable<LegacyRoute.WalletSots> {}
                composable<LegacyRoute.WalletArchivalSots> {}
                composable<LegacyRoute.WalletArchivedCells> {}
                composable<LegacyRoute.WalletAddress> {}
                composable<LegacyRoute.WalletReceive> {}
                composable<LegacyRoute.WalletSend> {}
                composable<LegacyRoute.TransactionDetails> {}
                composable<LegacyRoute.CentralAddressTransactionHistory> {}
            }
        }

        return previous
    }

    private fun restore(previous: NavHostController): NavHostController {
        val current = controller()
        current.restoreState(checkNotNull(previous.saveState()))
        current.graph = current.createGraph(startDestination = Route.Wallet) {
            walletTabNavGraph(current, PagerState { 2 })
        }

        return current
    }

    private fun controller(): NavHostController {
        val context = ApplicationProvider.getApplicationContext<Context>()

        return NavHostController(context).apply {
            navigatorProvider.addNavigator(ComposeNavigator())
        }
    }

    private fun onMain(block: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { block() }
    }

    private object LegacyRoute {
        @Serializable
        @SerialName(PREFIX + "Wallet")
        data object Wallet

        @Serializable
        @SerialName(PREFIX + "WalletDetails")
        data object WalletDetails

        @Serializable
        @SerialName(PREFIX + "WalletSots")
        data object WalletSots

        @Serializable
        @SerialName(PREFIX + "WalletArchivalSots")
        data object WalletArchivalSots

        @Serializable
        @SerialName(PREFIX + "WalletArchivedCells")
        data class WalletArchivedCells(val tokenName: String)

        @Serializable
        @SerialName(PREFIX + "WalletAddress")
        data class WalletAddress(val address: String, val tokenName: String)

        @Serializable
        @SerialName(PREFIX + "WalletReceive")
        data class WalletReceive(val addressId: Long, val tokenName: String)

        @Serializable
        @SerialName(PREFIX + "WalletSend")
        data class WalletSend(val addressId: Long, val tokenName: String)

        @Serializable
        @SerialName(PREFIX + "TransactionDetails")
        data class TransactionDetails(val transactionId: Long? = null, val focusAml: Boolean = false)

        @Serializable
        @SerialName(PREFIX + "CentralAddressTransactionHistory")
        data class CentralAddressTransactionHistory(val transactionId: Long? = null)
    }

    private companion object {
        const val PREFIX = "com.profpay.wallet.presentation.ui.navigation.Route."
    }
}
