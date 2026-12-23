package com.profpay.feature.wallet.presentation.receive

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

sealed interface ReceiveState {
    data object Loading : ReceiveState
    data object Unavailable : ReceiveState

    data class Ready(
        val cell: WalletAddressLocal,
        val walletName: String?,
        val tokenName: String,
    ) : ReceiveState
}

@HiltViewModel(assistedFactory = ReceiveViewModel.Factory::class)
class ReceiveViewModel @AssistedInject constructor(
    @Assisted addressId: Long,
    @Assisted tokenName: String,
    addresses: AddressLocalRepository,
    wallets: WalletProfileLocalRepository,
    tron: TronAddressApi,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(addressId: Long, tokenName: String): ReceiveViewModel
    }

    val state = flow {
        // Имя берём у владельца выбранной соты, даже если активный кошелёк уже сменился.
        val result = try {
            val cell = addresses.getById(addressId)
            if (cell == null || !tron.isValidTronAddress(cell.address)) {
                ReceiveState.Unavailable
            } else {
                ReceiveState.Ready(cell, wallets.getNameById(cell.walletId), tokenName)
            }
        } catch (_: SQLiteException) {
            ReceiveState.Unavailable
        }

        emit(result)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ReceiveState.Loading)
}
