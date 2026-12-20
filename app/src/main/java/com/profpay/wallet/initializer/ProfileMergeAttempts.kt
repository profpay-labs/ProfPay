package com.profpay.wallet.initializer

import android.content.SharedPreferences
import com.profpay.domain.user.repository.LocalProfileForRestore
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileMergeAttempts @Inject constructor(
    private val preferences: SharedPreferences,
) {
    @Synchronized
    internal fun attach(profile: LocalProfileForRestore): LocalProfileForRestore {
        val roots = profile.wallets.map { it.general.address }
        val owner = profile.expectedUserId
        if (!profile.enrollment || owner == null || roots.size < 2 || profile.appId.startsWith("local:")) return profile

        val scope = listOf(profile.appId, owner.toString(), profile.backup?.id.orEmpty(), profile.central?.address.orEmpty())
        val ordered = scope + roots.first() + roots.drop(1).sorted()
        val encoded = ordered.joinToString("") { "${it.length}:$it" }
        val digest = MessageDigest.getInstance("SHA-256").digest(encoded.encodeToByteArray())
        val fingerprint = digest.joinToString("") { "%02x".format(it) }
        val key = "$PREFIX$fingerprint"

        // Записываем только идентификатор попытки. Ключи и согласие с сервера остаются вне журнала.
        val attempt = preferences.getString(key, null) ?: run {
            if (profile.mergeToken == null) return profile

            UUID.randomUUID().toString().also { check(preferences.edit().putString(key, it).commit()) }
        }

        return profile.copy(mergeAttemptId = attempt)
    }

    @Synchronized
    internal fun complete(attempt: String) {
        val entry = preferences.all.entries.firstOrNull { it.key.startsWith(PREFIX) && it.value == attempt } ?: return
        preferences.edit().remove(entry.key).apply()
    }

    private companion object {
        const val PREFIX = "profile_merge_attempt/"
    }
}
