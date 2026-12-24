package com.profpay.feature.wallet.presentation.receive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletAddressQueries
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
    queries: WalletAddressQueries,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(addressId: Long, tokenName: String): ReceiveViewModel
    }

    val state = flow {
        val address = queries.receiveAddress(addressId)
        emit(address?.let { ReceiveState.Ready(it.cell, it.walletName, tokenName) } ?: ReceiveState.Unavailable)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ReceiveState.Loading)
}
