package com.profpay.wallet.initializer

import android.util.Log
import com.bugfender.sdk.Bugfender
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.InstallationEnrollment
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppInitializer @Inject constructor(
    private val appStateRepository: AppStateRepository,
    private val installation: InstallationEnrollment,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun initialize() = withContext(ioDispatcher) {
        if (WalletSpace.current == WalletSpace.Primary && BuildConfig.BUGFENDER_API_KEY.isNotBlank()) {
            Bugfender.setDeviceBoolean("app.first_started", appStateRepository.getAppState() == AppState.NotRegistered)
        }

        try {
            centralAddressLocalRepository.migrateLegacyKey()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // Недоступность Keystore не должна закрывать доступ к остальным кошелькам.
            Log.e("SystemTRX", "Миграция ключа отложена (${error.javaClass.simpleName})")
        }
    }

    suspend fun registerDevice() {
        if (appStateRepository.getAppState() == AppState.NotRegistered) installation.deviceToken()
    }
}
