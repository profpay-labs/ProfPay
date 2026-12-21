package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.wallet.ReplaceSot
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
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

    fun observeCells(blockchainName: String) = activeWalletManager.activeWalletIdFlow
        .flatMapLatest { walletId ->
            addressLocalRepository.observeSotsWithTokensByBlockchain(walletId, blockchainName)
                .onStart { emit(emptyList()) }
        }.flowOn(ioDispatcher)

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
