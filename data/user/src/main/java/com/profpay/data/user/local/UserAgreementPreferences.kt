package com.profpay.data.user.local

import android.content.SharedPreferences
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.common.ext.editAndCommit
import com.profpay.domain.user.repository.UserAgreement
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class UserAgreementPreferences @Inject constructor(
    private val preferences: SharedPreferences,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : UserAgreement {
    override fun isAccepted(): Boolean = preferences.getBoolean(ACCEPTED_RULES, false)

    override suspend fun accept(): Boolean = withContext(io) {
        preferences.editAndCommit { putBoolean(ACCEPTED_RULES, true) }
    }

    companion object {
        const val ACCEPTED_RULES = "ACCEPTED_RULES"
    }
}
