package com.profpay.wallet.presentation.ui.navigation

import android.content.Context
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.createGraph
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.onboardingNavGraph
import com.profpay.wallet.presentation.navigation.walletSetupNavGraph
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingNavigationCompatibilityTest {
    @Test
    fun firstLaunchRestoresTheCreationStack() = onMain {
        assertRestored(
            LegacyRoute.OnboardingChoice,
            LegacyRoute.CreateWallet,
            LegacyRoute.SeedPhraseConfirmation,
            LegacyRoute.WalletCreated,
        )
    }

    @Test
    fun firstLaunchRestoresBackupAndSeedRecovery() = onMain {
        assertRestored(
            LegacyRoute.OnboardingChoice,
            LegacyRoute.RestoreFromBackup,
            LegacyRoute.RecoverWallet,
            LegacyRoute.WalletRecoveryProgress,
        )
    }

    @Test
    fun walletManagementRestoresAdditionalWalletCreation() = onMain {
        assertRestored(
            Route.WalletDetails,
            LegacyRoute.CreateWalletFromWalletSystem,
            LegacyRoute.SeedPhraseConfirmationFromWalletSystem,
            LegacyRoute.WalletAddedFromWalletSystem,
        )
    }

    @Test
    fun walletManagementRestoresTheNestedRecoveryStack() = onMain {
        assertRestored(
            Route.WalletDetails,
            LegacyRoute.WalletSystemOnboardingGraph,
            LegacyRoute.RestoreFromBackup,
            LegacyRoute.RecoverWalletFromWalletSystem,
            LegacyRoute.RecoveringWalletAddingFromWalletSystem,
        )
    }

    private fun assertRestored(start: Any, vararg steps: Any) {
        val firstLaunch = start == LegacyRoute.OnboardingChoice
        val root = if (firstLaunch) Route.OnboardingGraph else Route.Wallet
        val previous = controller()

        previous.graph = previous.createGraph(startDestination = root) {
            if (firstLaunch) {
                navigation<Route.OnboardingGraph>(startDestination = LegacyRoute.OnboardingChoice) {
                    composable<LegacyRoute.OnboardingChoice> {}
                    composable<LegacyRoute.CreateWallet> {}
                    composable<LegacyRoute.SeedPhraseConfirmation> {}
                    composable<LegacyRoute.WalletCreated> {}
                    composable<LegacyRoute.RestoreFromBackup> {}
                    composable<LegacyRoute.RecoverWallet> {}
                    composable<LegacyRoute.WalletRecoveryProgress> {}
                }
            } else {
                navigation<Route.Wallet>(startDestination = Route.WalletDetails) {
                    composable<Route.WalletDetails> {}
                    navigation<LegacyRoute.WalletSystemOnboardingGraph>(
                        startDestination = LegacyRoute.WalletSystemOnboardingChoice,
                    ) {
                        composable<LegacyRoute.WalletSystemOnboardingChoice> {}
                        composable<LegacyRoute.CreateWalletFromWalletSystem> {}
                        composable<LegacyRoute.SeedPhraseConfirmationFromWalletSystem> {}
                        composable<LegacyRoute.WalletAddedFromWalletSystem> {}
                        composable<LegacyRoute.RestoreFromBackup> {}
                        composable<LegacyRoute.RecoverWalletFromWalletSystem> {}
                        composable<LegacyRoute.RecoveringWalletAddingFromWalletSystem> {}
                    }
                }
            }
        }

        val expected = mutableListOf(checkNotNull(previous.currentDestination?.route))
        for (step in steps) {
            previous.navigate(step)
            expected += checkNotNull(previous.currentDestination?.route)
        }

        val state = checkNotNull(previous.saveState())
        val current = controller()
        current.restoreState(state)
        current.graph = current.createGraph(startDestination = root) {
            if (firstLaunch) {
                onboardingNavGraph(current) {}
            } else {
                navigation<Route.Wallet>(startDestination = Route.WalletDetails) {
                    composable<Route.WalletDetails> {}
                    walletSetupNavGraph(current)
                }
            }
        }

        for (route in expected.drop(1).asReversed()) {
            assertEquals(route, current.currentDestination?.route)
            assertTrue(current.popBackStack())
        }

        assertEquals(expected.first(), current.currentDestination?.route)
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
        @SerialName(PREFIX + "OnboardingChoice")
        data object OnboardingChoice

        @Serializable
        @SerialName(PREFIX + "CreateWallet")
        data object CreateWallet

        @Serializable
        @SerialName(PREFIX + "SeedPhraseConfirmation")
        data object SeedPhraseConfirmation

        @Serializable
        @SerialName(PREFIX + "WalletCreated")
        data object WalletCreated

        @Serializable
        @SerialName(PREFIX + "RestoreFromBackup")
        data object RestoreFromBackup

        @Serializable
        @SerialName(PREFIX + "RecoverWallet")
        data object RecoverWallet

        @Serializable
        @SerialName(PREFIX + "WalletRecoveryProgress")
        data object WalletRecoveryProgress

        @Serializable
        @SerialName(PREFIX + "WalletSystemOnboardingGraph")
        data object WalletSystemOnboardingGraph

        @Serializable
        @SerialName(PREFIX + "WalletSystemOnboardingChoice")
        data object WalletSystemOnboardingChoice

        @Serializable
        @SerialName(PREFIX + "CreateWalletFromWalletSystem")
        data object CreateWalletFromWalletSystem

        @Serializable
        @SerialName(PREFIX + "SeedPhraseConfirmationFromWalletSystem")
        data object SeedPhraseConfirmationFromWalletSystem

        @Serializable
        @SerialName(PREFIX + "WalletAddedFromWalletSystem")
        data object WalletAddedFromWalletSystem

        @Serializable
        @SerialName(PREFIX + "RecoverWalletFromWalletSystem")
        data object RecoverWalletFromWalletSystem

        @Serializable
        @SerialName(PREFIX + "RecoveringWalletAddingFromWalletSystem")
        data object RecoveringWalletAddingFromWalletSystem
    }

    private companion object {
        const val PREFIX = "com.profpay.wallet.presentation.ui.navigation.Route."
    }
}
