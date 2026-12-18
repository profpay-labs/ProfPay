package com.profpay.wallet.presentation.viewmodel.wallet

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.presentation.ui.navigation.Route
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

internal sealed interface ReceiveState {
    data object Loading : ReceiveState
    data object Unavailable : ReceiveState

    data class Ready(
        val cell: WalletAddressLocal,
        val walletName: String?,
        val tokenName: String,
    ) : ReceiveState
}

@HiltViewModel
internal class ReceiveViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    addresses: AddressLocalRepository,
    wallets: WalletProfileLocalRepository,
    tron: TronAddressApi,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<Route.WalletReceive>()

    val state = flow {
        // Имя берём у владельца выбранной соты, даже если активный кошелёк уже сменился.
        val result = try {
            val cell = addresses.getById(route.addressId)
            if (cell == null || !tron.isValidTronAddress(cell.address)) {
                ReceiveState.Unavailable
            } else {
                ReceiveState.Ready(cell, wallets.getNameById(cell.walletId), route.tokenName)
            }
        } catch (_: SQLiteException) {
            ReceiveState.Unavailable
        }

        emit(result)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ReceiveState.Loading)
}
