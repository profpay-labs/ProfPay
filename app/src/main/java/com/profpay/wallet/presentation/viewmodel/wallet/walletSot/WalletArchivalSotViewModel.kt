package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.ViewModel
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WalletArchivalSotViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val activeWalletManager: ActiveWalletManager,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    fun observeCells(blockchainName: String) = activeWalletManager.activeWalletIdFlow
        .flatMapLatest { walletId ->
            addressLocalRepository.observeArchivalAddressesWithTokens(walletId, blockchainName)
                .onStart { emit(emptyList()) }
        }.flowOn(ioDispatcher)
}
