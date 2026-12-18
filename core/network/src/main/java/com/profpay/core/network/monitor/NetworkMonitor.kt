package com.profpay.core.network.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

enum class ConnectionIssue { Internet, Server, Tron, Profile }

data class ConnectionState(
    val internet: Boolean = true,
    val serverUnavailable: Boolean = false,
    val tronUnavailable: Boolean = false,
    val profilePending: Boolean = false,
) {
    val issue: ConnectionIssue?
        get() = when {
            !internet -> ConnectionIssue.Internet
            serverUnavailable -> ConnectionIssue.Server
            tronUnavailable -> ConnectionIssue.Tron
            profilePending -> ConnectionIssue.Profile
            else -> null
        }
}

@Singleton
class NetworkMonitor @Inject constructor(@ApplicationContext context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val current = MutableStateFlow(ConnectionState(internet = validated()))
    val state = current.asStateFlow()
    val isConnected = state.map { it.internet }.distinctUntilChanged()

    init {
        // Следим за маршрутом по умолчанию. Подключение к Wi-Fi ещё не означает доступ в интернет.
        manager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                current.update { it.copy(internet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) }
            }

            override fun onLost(network: Network) {
                current.update { it.copy(internet = false) }
            }
        })
    }

    private fun validated(): Boolean = manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    fun recheck() {
        current.update { it.copy(internet = validated()) }
    }

    fun serverUnavailable(unavailable: Boolean) {
        current.update { it.copy(serverUnavailable = unavailable) }
    }

    fun tronUnavailable(unavailable: Boolean) {
        current.update { it.copy(tronUnavailable = unavailable) }
    }

    fun profilePending(pending: Boolean) {
        current.update { it.copy(profilePending = pending) }
    }
}
