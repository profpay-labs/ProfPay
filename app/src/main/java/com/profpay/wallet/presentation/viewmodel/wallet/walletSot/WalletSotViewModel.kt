package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.liveData
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.wallet.ReplaceSot
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class WalletSotViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val activeWalletManager: ActiveWalletManager,
    private val replaceSot: ReplaceSot,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val changing = MutableStateFlow(false)
    private val failure = MutableStateFlow<String?>(null)
    val replacementError = failure.asStateFlow()

    fun getAddressesSotsWithTokensByBlockchain(
        blockchainName: String,
    ): LiveData<List<AddressWithTokensLocal>> {
        val walletId = activeWalletManager.activeWalletId
        return liveData(ioDispatcher) {
            emitSource(addressLocalRepository.observeSotsWithTokensByBlockchain(walletId, blockchainName).asLiveData())
        }
    }

    fun clearError() {
        failure.value = null
    }

    fun creationOfANewCell(cell: WalletAddressLocal) = viewModelScope.launch {
        if (!changing.compareAndSet(expect = false, update = true)) return@launch
        failure.value = null

        try {
            failure.value = when (replaceSot(cell)) {
                ReplaceSot.Outcome.Replaced -> null
                ReplaceSot.Outcome.ChangedElsewhere -> "Сота уже изменилась. Проверьте текущий адрес."
                ReplaceSot.Outcome.Unconfirmed -> REPLACEMENT_UNCONFIRMED
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure.value = REPLACEMENT_UNCONFIRMED
        } finally {
            changing.value = false
        }
    }

    private companion object {
        const val REPLACEMENT_UNCONFIRMED =
            "Не удалось подтвердить замену. Обновите адреса кошелька и проверьте текущую соту."
    }
}
