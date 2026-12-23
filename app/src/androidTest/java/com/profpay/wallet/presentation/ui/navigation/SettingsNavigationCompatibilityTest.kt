package com.profpay.wallet.presentation.ui.navigation

import android.content.Context
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.feature.auth.presentation.navigation.openPinChange
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.settingsTabNavGraph
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsNavigationCompatibilityTest {
    @Test
    fun restoresTheSettingsSectionsFromThePreviousGraph() = onMain {
        val sections = listOf(
            LegacyRoute.SettingsAccount,
            LegacyRoute.SettingsNotifications,
            LegacyRoute.SettingsAml,
            LegacyRoute.WalletBackups,
            LegacyRoute.SettingsEmergency,
        )

        for (section in sections) {
            val previous = legacyController()
            val home = previous.currentDestination?.route
            previous.navigate(LegacyRoute.SettingsSecurity)
            val security = previous.currentDestination?.route
            previous.navigate(section)

            val current = restore(previous)
            assertEquals(previous.currentDestination?.route, current.currentDestination?.route)
            assertTrue(current.popBackStack())
            assertEquals(security, current.currentDestination?.route)
            assertTrue(current.popBackStack())
            assertEquals(home, current.currentDestination?.route)
        }
    }

    @Test
    fun restoresDevicesWithTheAfterMergeArgument() = onMain {
        val previous = legacyController()
        val target = Route.SettingsDevices(afterMerge = true)
        previous.navigate(target)

        val current = restore(previous)

        assertEquals(target, current.currentBackStackEntry?.toRoute<Route.SettingsDevices>())
    }

    @Test
    fun restoresBothPinStepsAndReturnsToSecurityAfterConfirmation() = onMain {
        val previous = legacyController()
        previous.navigate(LegacyRoute.SettingsSecurity)
        val security = previous.currentDestination?.route

        previous.navigate(LegacyRoute.SettingsPinChange)
        val oldPin = previous.currentDestination?.route
        val current = restore(previous)
        assertEquals(oldPin, current.currentDestination?.route)
        assertTrue(current.popBackStack())
        assertEquals(security, current.currentDestination?.route)

        current.openPinChange()
        assertEquals(oldPin, current.currentDestination?.route)

        previous.navigate(LegacyRoute.SettingsPinCreate) {
            popUpTo<LegacyRoute.SettingsPinChange> { inclusive = true }
        }
        val afterConfirmation = restore(previous)
        assertEquals(previous.currentDestination?.route, afterConfirmation.currentDestination?.route)
        assertTrue(afterConfirmation.popBackStack())
        assertEquals(security, afterConfirmation.currentDestination?.route)
    }

    private fun legacyController(): NavHostController {
        val previous = controller()

        previous.graph = previous.createGraph(startDestination = Route.SettingsGraph) {
            navigation<Route.SettingsGraph>(startDestination = LegacyRoute.Settings) {
                composable<LegacyRoute.Settings> {}
                composable<LegacyRoute.SettingsAccount> {}
                composable<LegacyRoute.SettingsNotifications> {}
                composable<LegacyRoute.SettingsSecurity> {}
                composable<LegacyRoute.SettingsAml> {}
                composable<LegacyRoute.WalletBackups> {}
                composable<LegacyRoute.SettingsEmergency> {}
                composable<LegacyRoute.SettingsPinChange> {}
                composable<LegacyRoute.SettingsPinCreate> {}
                composable<Route.SettingsDevices> {}
            }
        }

        return previous
    }

    private fun restore(previous: NavHostController): NavHostController {
        val current = controller()
        current.restoreState(checkNotNull(previous.saveState()))
        current.graph = current.createGraph(startDestination = Route.SettingsGraph) {
            settingsTabNavGraph(current) { error("No UI content is composed during stack restoration") }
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
        @SerialName(PREFIX + "Settings")
        data object Settings

        @Serializable
        @SerialName(PREFIX + "SettingsAccount")
        data object SettingsAccount

        @Serializable
        @SerialName(PREFIX + "SettingsNotifications")
        data object SettingsNotifications

        @Serializable
        @SerialName(PREFIX + "SettingsSecurity")
        data object SettingsSecurity

        @Serializable
        @SerialName(PREFIX + "SettingsAml")
        data object SettingsAml

        @Serializable
        @SerialName(PREFIX + "WalletBackups")
        data object WalletBackups

        @Serializable
        @SerialName(PREFIX + "SettingsEmergency")
        data object SettingsEmergency

        @Serializable
        @SerialName(PREFIX + "SettingsPinChange")
        data object SettingsPinChange

        @Serializable
        @SerialName(PREFIX + "SettingsPinCreate")
        data object SettingsPinCreate
    }

    private companion object {
        const val PREFIX = "com.profpay.wallet.presentation.ui.navigation.Route."
    }
}
