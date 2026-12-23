package com.profpay.feature.wallet.presentation.systemtrx

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.repository.ReissueCentralAddressRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltViewModel
class ReissueCentralAddressViewModel @Inject constructor(
    private val repository: ReissueCentralAddressRepository,
) : ViewModel() {

    fun reissueCentralAddress() = viewModelScope.launch {
        repository.changeCentralAddress()
    }
}
