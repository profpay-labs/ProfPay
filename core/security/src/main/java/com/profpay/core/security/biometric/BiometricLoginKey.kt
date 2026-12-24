package com.profpay.core.security.biometric

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BiometricLoginKey @Inject constructor() {
    private val store by lazy {
        KeyStore.getInstance(PROVIDER).apply { load(null) }
    }

    @Synchronized
    fun bindAfterPin(): Boolean = availableOrNull {
        try {
            if (newOperation() != null) return@availableOrNull true
        } catch (_: KeyPermanentlyInvalidatedException) {
            store.deleteEntry(ALIAS)
        } catch (_: UnrecoverableKeyException) {
            store.deleteEntry(ALIAS)
        }

        val parameters = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            parameters.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            parameters.setUserAuthenticationValidityDurationSeconds(-1)
        }

        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
            init(parameters.build())
        }.generateKey()
        true
    } == true

    fun prepare(): Cipher? = availableOrNull { newOperation() }

    fun authenticate(operation: Cipher): Boolean = try {
        availableOrNull {
            // Сессия открывается только после завершения операции в Keystore.
            operation.doFinal(byteArrayOf(0))
            true
        } == true
    } catch (_: IllegalStateException) {
        false
    }

    private fun newOperation(): Cipher? {
        val key = store.getKey(ALIAS, null) as? SecretKey ?: return null

        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    private inline fun <T> availableOrNull(action: () -> T): T? = try {
        action()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: ProviderException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "profpay_biometric_login_v1"
    }
}
