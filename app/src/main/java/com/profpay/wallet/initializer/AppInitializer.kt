package com.profpay.wallet.initializer

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.bugfender.sdk.Bugfender
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.PrefKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.pushy.sdk.Pushy
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

@Singleton
class AppInitializer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val appStateRepository: AppStateRepository,
    private val sharedPrefs: SharedPreferences,
    private val profiles: ProfileLocalRepository,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val registration = Mutex()

    suspend fun initialize() = withContext(ioDispatcher) {
        if (WalletSpace.current == WalletSpace.Primary) {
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

    suspend fun installationId(): String {
        val existing = profiles.savedAppId()?.takeIf { it.isNotBlank() }
        val saved = sharedPrefs.getString(INSTALLATION_ID, null)
        val id = WalletSpace.current.installationId(existing ?: saved?.takeIf { it.isNotBlank() })

        // Сохраняем идентификатор до первого HTTP-запроса, включая запуск после сбоя.
        if (saved != id) check(sharedPrefs.edit().putString(INSTALLATION_ID, id).commit())

        return id
    }

    suspend fun registerDevice() {
        if (appStateRepository.getAppState() == AppState.NotRegistered) deviceToken()
    }

    suspend fun deviceToken(): String? = withContext(ioDispatcher) {
        registration.withLock {
            sharedPrefs.getString(PrefKeys.DEVICE_TOKEN, null)?.takeIf { it.isNotBlank() }?.let { return@withLock it }
            profiles.getDeviceToken()?.takeIf { it.isNotBlank() }?.let { return@withLock it }

            if (WalletSpace.current != WalletSpace.Primary) {
                val credential = UUID.randomUUID().toString()
                check(sharedPrefs.edit().putString(PrefKeys.DEVICE_TOKEN, credential).commit())

                return@withLock credential
            }

            repeat(3) { attempt ->
                try {
                    val token = Pushy.register(context)
                    check(token.isNotBlank())
                    check(sharedPrefs.edit().putString(PrefKeys.DEVICE_TOKEN, token).commit())

                    return@withLock token
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("Pushy", "Регистрация отложена (${error.javaClass.simpleName})")
                    if (attempt < 2) delay((2_000L shl attempt).milliseconds)
                }
            }

            null
        }
    }

    private companion object {
        const val INSTALLATION_ID = "profpay_installation_id"
    }
}
