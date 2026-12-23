package com.profpay.wallet.presentation.ui.navigation

import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.domain.user.model.AppState
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.determineStartRoute
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OfflineNavigationTest {
    @Test
    fun localWalletOpensWithoutWaitingForServerIdentity() {
        assertEquals(Route.MainGraph, determineStartRoute(AppState.NeedsProfileRestore, true))
        assertEquals(Route.Welcome, determineStartRoute(AppState.NeedsProfileRestore, false))
        assertEquals(Route.OnboardingGraph, determineStartRoute(AppState.NotRegistered, true))
        assertEquals(Route.OnboardingGraph, determineStartRoute(AppState.Registered(1, "app", 0), true))
        assertEquals(Route.MainGraph, determineStartRoute(AppState.Registered(1, "app", 1), true))
    }

    @Test
    fun internetRecoveryStillRequiresProfileRecovery() {
        val offline = ConnectionState(internet = false, profilePending = true)

        assertEquals(ConnectionIssue.Internet, offline.issue)
        assertEquals(ConnectionIssue.Profile, offline.copy(internet = true).issue)
        assertEquals(null, ConnectionState().issue)
    }
}
