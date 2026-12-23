package com.profpay.core.security.profile

import com.profpay.core.security.lock.AppLockManager.UnlockedSession

interface ProfileSynchronization {
    suspend fun synchronize(session: UnlockedSession? = null, recoveryCode: String? = null, force: Boolean = false)
}
