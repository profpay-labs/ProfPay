package com.profpay.core.security.profile

import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.profpay.core.common.WalletSpace
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named

// Intent переносит одноразовый билет. Ни открытый PIN, ни разрешение на вход в Bundle не сохраняются.
class ProfileHandoff @Inject constructor(
    @param:Named("access") private val store: DataStore<Preferences>,
) {
    suspend fun issue(target: WalletSpace): String {
        val token = UUID.randomUUID().toString()

        store.edit {
            it[TICKET] = digest(target, token)
            it[ISSUED] = SystemClock.elapsedRealtime()
        }

        return token
    }

    suspend fun consume(target: WalletSpace, token: String): Boolean {
        if (token.length != 36) return false

        var accepted = false
        store.edit {
            if (it[TICKET] != digest(target, token)) return@edit

            val issued = it[ISSUED]
            it.remove(ISSUED)
            it.remove(TICKET)

            accepted = issued != null && SystemClock.elapsedRealtime() - issued in 0 until 15_000L
        }

        return accepted
    }

    private fun digest(target: WalletSpace, token: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("${target.name}/$token".encodeToByteArray())

        return Base64.getEncoder().encodeToString(bytes)
    }

    private companion object {
        val TICKET = stringPreferencesKey("profile_handoff")
        val ISSUED = longPreferencesKey("profile_handoff_time")
    }
}
