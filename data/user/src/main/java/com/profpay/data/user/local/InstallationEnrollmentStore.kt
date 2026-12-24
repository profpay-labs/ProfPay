package com.profpay.data.user.local

import android.content.SharedPreferences
import android.util.Log
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.common.ext.editAndCommit
import com.profpay.core.security.InstallationSecret
import com.profpay.domain.user.repository.InstallationEnrollment
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

fun interface DevicePushToken {
    fun register(): String
}

@Singleton
class InstallationEnrollmentStore @Inject constructor(
    private val preferences: SharedPreferences,
    private val profiles: ProfileLocalRepository,
    private val secret: InstallationSecret,
    private val pushToken: DevicePushToken,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : InstallationEnrollment {
    private val registration = Mutex()

    override fun installationSecret(): String = secret.getOrCreate()

    override suspend fun installationId(): String {
        val existing = profiles.savedAppId()?.takeIf { it.isNotBlank() }
        val saved = preferences.getString(INSTALLATION_ID, null)
        val id = WalletSpace.current.installationId(existing ?: saved?.takeIf { it.isNotBlank() })

        // Сохраняем идентификатор до первого HTTP-запроса, включая запуск после сбоя.
        if (saved != id) {
            check(preferences.editAndCommit { putString(INSTALLATION_ID, id) })
        }

        return id
    }

    override suspend fun deviceToken(): String? = withContext(ioDispatcher) {
        registration.withLock {
            preferences.getString(DEVICE_TOKEN, null)?.takeIf { it.isNotBlank() }?.let { return@withLock it }
            profiles.getDeviceToken()?.takeIf { it.isNotBlank() }?.let { return@withLock it }

            if (WalletSpace.current != WalletSpace.Primary) {
                val credential = UUID.randomUUID().toString()
                check(preferences.editAndCommit { putString(DEVICE_TOKEN, credential) })

                return@withLock credential
            }

            registerPushToken()
        }
    }

    private suspend fun registerPushToken(): String? {
        repeat(3) { attempt ->
            try {
                val token = pushToken.register()
                check(token.isNotBlank())

                check(preferences.editAndCommit { putString(DEVICE_TOKEN, token) })

                return token
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.w("Pushy", "Регистрация отложена (${error.javaClass.simpleName})")
                if (attempt < 2) delay((2_000L shl attempt).milliseconds)
            }
        }

        return null
    }

    companion object {
        const val DEVICE_TOKEN = "device_token"
        private const val INSTALLATION_ID = "profpay_installation_id"
    }
}
