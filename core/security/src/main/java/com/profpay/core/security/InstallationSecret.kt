package com.profpay.core.security

import android.content.Context
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.ext.editAndCommit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InstallationSecret @Inject constructor(
    @ApplicationContext context: Context,
    private val crypto: CryptoManager,
) {
    private val prefs = context.getSharedPreferences(
        WalletSpace.fromContext(context).storageName("profpay_device_credential"), Context.MODE_PRIVATE,
    )

    @Synchronized
    fun read(): String? {
        val encoded = prefs.getString(ALIAS, null) ?: return null
        val stored = Base64.getDecoder().decode(encoded)
        val secret = crypto.decrypt(ALIAS, stored.copyOfRange(0, 12), stored.copyOfRange(12, stored.size))

        return try {
            Base64.getUrlEncoder().withoutPadding().encodeToString(secret)
        } finally {
            secret.fill(0)
        }
    }

    @Synchronized
    fun getOrCreate(): String {
        read()?.let { return it }

        val secret = ByteArray(32).also(SecureRandom()::nextBytes)
        try {
            val encrypted = crypto.encrypt(ALIAS, secret)
            val encoded = Base64.getEncoder().encodeToString(encrypted.iv + encrypted.cipherText)

            check(prefs.editAndCommit { putString(ALIAS, encoded) })

            return Base64.getUrlEncoder().withoutPadding().encodeToString(secret)
        } finally {
            secret.fill(0)
        }
    }

    private companion object {
        const val ALIAS = "profile_installation_secret"
    }
}
