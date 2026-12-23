package com.profpay.feature.onboarding.presentation.welcome

import androidx.lifecycle.ViewModel
import com.profpay.domain.user.repository.UserAgreement
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class WelcomingViewModel @Inject constructor(
    private val agreement: UserAgreement,
) : ViewModel() {
    suspend fun acceptAgreement(): Boolean = agreement.accept()
}
