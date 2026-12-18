package com.profpay.wallet.presentation.viewmodel.createorrecovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.repository.WalletGenerationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RecoverWalletViewModel @Inject constructor(
    private val wallets: WalletGenerationRepository,
) : ViewModel() {
    val recoveryResult = wallets.recoveryResult

    // На экран подтверждения переходим только после новой отправки формы.
    private val _submission = MutableStateFlow<RecoveryResult?>(null)
    val submission = _submission.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking = _checking.asStateFlow()

    fun recoverWallet(mnemonic: String) {
        if (!_checking.compareAndSet(false, true)) return

        viewModelScope.launch {
            try {
                wallets.clearRecoveryResult()
                wallets.recoverWalletFromMnemonic(mnemonic)
                _submission.value = recoveryResult.value
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _submission.value = RecoveryResult.Error(error)
            } finally {
                _checking.value = false
            }
        }
    }

    fun clearRecoveryResult() = wallets.clearRecoveryResult()

    fun consumeSubmission() {
        _submission.value = null
    }
}
