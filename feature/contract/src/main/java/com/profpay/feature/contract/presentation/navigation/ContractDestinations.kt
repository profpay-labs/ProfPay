package com.profpay.feature.contract.presentation.navigation

import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.profpay.feature.contract.presentation.overview.ContractRoute
import com.profpay.feature.contract.presentation.overview.GetSmartContractViewModel
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val DEAL_NOTIFICATION = "dealNotification"
private const val DEAL_ID = "dealId"
private const val DEAL_REQUEST_TIME = "dealRequestTime"

// Идентификатор назначения должен совпадать со старым стеком приложения.
@Serializable
@SerialName("com.profpay.wallet.presentation.ui.navigation.Route.SmartContractList")
data class SmartContractList(val dealId: Long? = null)

fun NavGraphBuilder.contractDestinations(
    onSystemTrx: () -> Unit,
    viewModel: @Composable () -> GetSmartContractViewModel = { hiltViewModel() },
) {
    composable<SmartContractList> { entry ->
        val route = entry.toRoute<SmartContractList>()
        val notification by entry.savedStateHandle.getStateFlow<Bundle?>(DEAL_NOTIFICATION, null)
            .collectAsStateWithLifecycle()
        val request = notification
        val dealId = if (request == null) {
            route.dealId
        } else {
            request.getLong(DEAL_ID).takeIf { request.containsKey(DEAL_ID) }
        }

        ContractRoute(
            viewModel = viewModel(),
            initialDealId = dealId,
            dealRequestTime = request?.getLong(DEAL_REQUEST_TIME) ?: 0L,
            goToSystemTRX = onSystemTrx,
        )
    }
}

fun NavController.openContractFromNotification(dealId: Long?) {
    val current = currentBackStackEntry
    if (current?.destination?.hasRoute<SmartContractList>() != true) {
        navigate(SmartContractList(dealId)) { launchSingleTop = true }
        return
    }

    // Меняем запрос в том же экране, чтобы повторное нажатие открыло даже ту же сделку.
    current.savedStateHandle[DEAL_NOTIFICATION] = Bundle(2).apply {
        if (dealId != null) putLong(DEAL_ID, dealId)
        putLong(DEAL_REQUEST_TIME, SystemClock.elapsedRealtimeNanos())
    }
}
