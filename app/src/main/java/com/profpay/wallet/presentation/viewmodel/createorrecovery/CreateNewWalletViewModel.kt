package com.profpay.wallet.presentation.viewmodel.createorrecovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.repository.WalletGenerationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class CreateNewWalletViewModel @Inject constructor(
    private val repository: WalletGenerationRepository,
) : ViewModel() {
    private val current = MutableStateFlow<CreateNewWalletState>(CreateNewWalletState.Loading)
    val state = current.asStateFlow()

    private var started = false

    // Только экран выдачи фразы может запустить генерацию, в том числе после смерти процесса.
    fun start() {
        if (started) return
        started = true

        viewModelScope.launch {
            current.value = try {
                CreateNewWalletState.Success(repository.generateNewWallet())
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
}

sealed interface CreateNewWalletState {
    data object Loading : CreateNewWalletState
    data object Failed : CreateNewWalletState

    data class Success(val walletData: GeneratedWalletData) : CreateNewWalletState
}
