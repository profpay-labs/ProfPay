package com.profpay.wallet.presentation.viewmodel.createorrecovery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.repository.WalletGenerationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CreateNewWalletViewModel @Inject constructor(
    private val repository: WalletGenerationRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val current = MutableStateFlow<CreateNewWalletState>(CreateNewWalletState.Loading)
    val state = current.asStateFlow()

    private var started = false

    fun start() {
        if (started) return
        started = true

        // В Bundle попадает только факт выдачи. Не подменяем уже скопированную фразу новой.
        if (savedState.get<Boolean>(PHRASE_ISSUED) == true) {
            current.value = CreateNewWalletState.Expired
            return
        }

        viewModelScope.launch {
            current.value = try {
                val wallet = repository.generateNewWallet()
                savedState[PHRASE_ISSUED] = true

                CreateNewWalletState.Success(wallet)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                CreateNewWalletState.Failed
            }
        }
    }

    override fun onCleared() {
        val generated = current.value as? CreateNewWalletState.Success
        current.value = CreateNewWalletState.Loading
        generated?.walletData?.entropy?.fill(0)
    }

    private companion object {
        const val PHRASE_ISSUED = "phrase_issued"
    }
}

sealed interface CreateNewWalletState {
    data object Loading : CreateNewWalletState

    data object Failed : CreateNewWalletState

    data object Expired : CreateNewWalletState

    data class Success(
        val walletData: GeneratedWalletData,
    ) : CreateNewWalletState
}
