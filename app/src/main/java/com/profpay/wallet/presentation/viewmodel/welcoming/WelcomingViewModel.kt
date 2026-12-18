package com.profpay.wallet.presentation.viewmodel.welcoming

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import com.profpay.core.common.di.IoDispatcher
import com.profpay.wallet.PrefKeys
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class WelcomingViewModel @Inject constructor(
    private val preferences: SharedPreferences,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    // Переходим к настройке кошелька только после записи согласия на диск.
    suspend fun acceptAgreement(): Boolean = withContext(ioDispatcher) {
        preferences.edit().putBoolean(PrefKeys.ACCEPTED_RULES, true).commit()
    }
}
