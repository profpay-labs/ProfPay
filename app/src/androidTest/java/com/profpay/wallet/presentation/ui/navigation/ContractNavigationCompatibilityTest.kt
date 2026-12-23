package com.profpay.wallet.presentation.ui.navigation

import android.content.Context
import android.os.Bundle
import androidx.lifecycle.ViewModelStore
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.contract.presentation.navigation.SmartContractList
import com.profpay.feature.contract.presentation.navigation.contractDestinations
import com.profpay.wallet.notification.NotificationTarget
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.navigateToNotification
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ContractNavigationCompatibilityTest {
    @Test
    fun restoresTheOverviewWithoutAnInitialDealAndReturnsToWallet() = onMain {
        val previous = legacyController()
        previous.navigate(LegacyContractList())

        val current = restore(previous)

        assertEquals(SmartContractList(), current.currentBackStackEntry?.toRoute<SmartContractList>())
        assertTrue(current.popBackStack())
        assertEquals(
            previous.getBackStackEntry(Route.WalletDetails).destination.id,
            current.currentDestination?.id,
        )
    }

    @Test
    fun restoresTheDealAndSavedNotificationAndReopensWithoutReplacingTheEntry() = onMain {
        val previous = legacyController()
        previous.navigate(LegacyContractList(dealId = 19L))
        checkNotNull(previous.currentBackStackEntry).savedStateHandle["dealNotification"] = Bundle(2).apply {
            putLong("dealId", 24L)
            putLong("dealRequestTime", 1L)
        }

        val current = restore(previous)
        val entry = checkNotNull(current.currentBackStackEntry)
        assertEquals(SmartContractList(19L), entry.toRoute<SmartContractList>())

        val restored = checkNotNull(entry.savedStateHandle.get<Bundle>("dealNotification"))
        assertEquals(24L, restored.getLong("dealId"))
        assertEquals(1L, restored.getLong("dealRequestTime"))

        current.navigateToNotification(NotificationTarget.Contract(24L))
        val repeated = checkNotNull(entry.savedStateHandle.get<Bundle>("dealNotification"))
        assertSame(entry, current.currentBackStackEntry)
        assertEquals(24L, repeated.getLong("dealId"))
        assertNotEquals(restored.getLong("dealRequestTime"), repeated.getLong("dealRequestTime"))

        current.navigateToNotification(NotificationTarget.Contract())
        val overview = checkNotNull(entry.savedStateHandle.get<Bundle>("dealNotification"))
        assertSame(entry, current.currentBackStackEntry)
        assertFalse(overview.containsKey("dealId"))
    }

    private fun legacyController(): NavHostController {
        val previous = controller()

        previous.graph = previous.createGraph(startDestination = Route.WalletDetails) {
            composable<Route.WalletDetails> {}
            composable<LegacyContractList> {}
        }

        return previous
    }

    private fun restore(previous: NavHostController): NavHostController {
        val current = controller()
        current.restoreState(checkNotNull(previous.saveState()))
        current.graph = current.createGraph(startDestination = Route.WalletDetails) {
            composable<Route.WalletDetails> {}
            contractDestinations(onSystemTrx = {})
        }

        return current
    }

    private fun controller(): NavHostController {
        val context = ApplicationProvider.getApplicationContext<Context>()

        return NavHostController(context).apply {
            navigatorProvider.addNavigator(ComposeNavigator())
            setViewModelStore(ViewModelStore())
        }
    }

    private fun onMain(block: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { block() }
    }

    @Serializable
    @SerialName("com.profpay.wallet.presentation.ui.navigation.Route.SmartContractList")
    private data class LegacyContractList(val dealId: Long? = null)
}
