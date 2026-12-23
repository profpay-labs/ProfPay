package com.profpay.data.user.local

import android.content.SharedPreferences
import androidx.core.content.edit
import com.profpay.core.common.ext.editAndCommit
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileMergeJournal
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileMergeAttempts @Inject constructor(
    private val preferences: SharedPreferences,
) : ProfileMergeJournal {
    @Synchronized
    override fun attach(profile: LocalProfileForRestore): LocalProfileForRestore {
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

            val id = UUID.randomUUID().toString()
            check(preferences.editAndCommit { putString(key, id) })

            id
        }

        return profile.copy(mergeAttemptId = attempt)
    }

    @Synchronized
    override fun complete(attempt: String) {
        val entry = preferences.all.entries.firstOrNull { it.key.startsWith(PREFIX) && it.value == attempt } ?: return

        preferences.edit { remove(entry.key) }
    }

    private companion object {
        const val PREFIX = "profile_merge_attempt/"
    }
}
