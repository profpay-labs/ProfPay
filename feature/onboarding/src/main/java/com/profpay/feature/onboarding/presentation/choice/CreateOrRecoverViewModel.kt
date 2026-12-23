package com.profpay.feature.onboarding.presentation.choice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class CreateOrRecoverViewModel @Inject constructor(
    appStateRepository: AppStateRepository,
) : ViewModel() {

    /**
     * Является ли это первым запуском (пользователь не зарегистрирован).
     */
    val isFirstStart: StateFlow<Boolean> = appStateRepository
        .observeAppState()
        .map { it is AppState.NotRegistered }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = true,
        )
}
