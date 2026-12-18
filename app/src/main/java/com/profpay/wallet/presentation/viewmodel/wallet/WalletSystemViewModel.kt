package com.profpay.wallet.presentation.viewmodel.wallet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.CryptoManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class WalletSystemViewModel @Inject constructor(
    private val wallets: WalletProfileLocalRepository,
    private val addresses: AddressLocalRepository,
    private val activeWallets: ActiveWalletManager,
    private val tron: TronAddressApi,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val cryptoManager: CryptoManager,
) : ViewModel() {
    val walletList = wallets.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currentWalletId = activeWallets.activeWalletIdFlow

    suspend fun selectWallet(walletId: Long) {
        activeWallets.setActiveWallet(walletId)

        // Главный экран считывает ID сразу при открытии, а DataStore обновляет поток асинхронно.
        currentWalletId.first { it == walletId }
    }

    suspend fun renameWallet(walletId: Long, name: String) {
        wallets.updateName(walletId, name)
    }

    suspend fun deleteWallet(walletId: Long) {
        wallets.delete(walletId)

        if (currentWalletId.value == walletId) {
            val next = wallets.observeAll().first().firstOrNull()
            selectWallet(next?.id ?: ActiveWalletManager.NO_WALLET_ID)
        }
    }

    suspend fun getSeedPhrase(walletId: Long): String = withContext(ioDispatcher) {
        val alias = addresses.getGeneralAddressByWalletId(walletId)
        val data = wallets.getCipherData(walletId)
        val entropy = cryptoManager.decrypt(alias, data.iv, data.cipherText)

        // Открытые данные нужны только пока собираем слова для выбранного кошелька.
        try {
            tron.getSeedPhraseByEntropy(entropy)
        } finally {
            entropy.fill(0)
        }
    }
}
