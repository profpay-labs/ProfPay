package com.profpay.wallet.presentation.viewmodel.wallet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.wallet.RevealWalletSeed
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class WalletSystemViewModel @Inject constructor(
    private val wallets: WalletProfileLocalRepository,
    private val activeWallets: ActiveWalletManager,
    internal val seedReveal: RevealWalletSeed,
) : ViewModel() {
    val walletList = wallets.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentWalletId = activeWallets.activeWalletIdFlow

    suspend fun selectWallet(walletId: Long) {
        activeWallets.setActiveWallet(walletId)
    }

    suspend fun renameWallet(walletId: Long, name: String) {
        wallets.updateName(walletId, name)
    }

    suspend fun deleteWallet(walletId: Long) {
        activeWallets.deleteWallet(walletId)
    }
}
