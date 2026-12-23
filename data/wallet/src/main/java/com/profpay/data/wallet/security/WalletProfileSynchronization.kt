package com.profpay.data.wallet.security

import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.core.security.profile.ProfileSynchronization
import com.profpay.domain.wallet.usecase.RestoreLocalProfile
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

class WalletProfileSynchronization @Inject constructor(
    private val restore: RestoreLocalProfile,
    private val lock: AppLockManager,
) : ProfileSynchronization {
    override suspend fun synchronize(session: UnlockedSession?, recoveryCode: String?, force: Boolean) {
        val expected = session ?: lock.unlockedSession.value ?: return

        restore.synchronize(
            requireAccess = {
                if (lock.unlockedSession.value !== expected) {
                    throw CancellationException("Profile recovery session ended")
                }
            },
            recoveryCode = recoveryCode,
            force = force,
        )
    }
}
