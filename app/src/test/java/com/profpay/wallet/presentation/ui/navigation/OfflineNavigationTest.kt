package com.profpay.wallet.presentation.ui.navigation

import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.domain.user.model.AppState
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
    fun internetRecoveryDoesNotMaskOtherOutages() {
        val offline = ConnectionState(internet = false, serverUnavailable = true, tronUnavailable = true)
        assertEquals(ConnectionIssue.Internet, offline.issue)
        val connected = offline.copy(internet = true)
        assertEquals(ConnectionIssue.Server, connected.issue)
        assertEquals(ConnectionIssue.Tron, connected.copy(serverUnavailable = false).issue)
        assertEquals(ConnectionIssue.Profile, ConnectionState(profilePending = true).issue)
    }
}
