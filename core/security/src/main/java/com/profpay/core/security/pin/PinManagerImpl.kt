package com.profpay.core.security.pin

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.CryptoManager
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.PinRetryAfter
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class PinManagerImpl @Inject constructor(
    @param:Named("access") private val dataStore: DataStore<Preferences>,
    private val cryptoManager: CryptoManager,
) : PinManager {
    private val secondary get() = WalletSpace.current == WalletSpace.Secondary

    override suspend fun hasPin(): Boolean {
        val prefs = dataStore.data.first()
        if (prefs[SECONDARY_PIN] != null) check(prefs[PIN_KEY] != null)
        if (secondary) check(prefs[ENABLED] == true && prefs[SECONDARY_PIN] != null)

        return prefs[PIN_KEY] != null
    }

    suspend fun configured(): Boolean = dataStore.data.first()[SECONDARY_PIN] != null

    suspend fun enabled(): Boolean = dataStore.data.first()[ENABLED] == true

    override suspend fun savePin(pin: String) = store(pin, secondary, setup = false)

    suspend fun configure(pin: String, requireAccess: () -> Unit = {}) {
        check(!secondary)
        store(pin, other = true, setup = true, requireAccess = requireAccess)
    }

    suspend fun reactivate(pin: String, requireAccess: () -> Unit = {}): Boolean {
        check(!secondary && !enabled())
        return verify(pin, allowSwitch = false, reactivate = true, requireAccess = requireAccess) == PinMatch.Other
    }

    suspend fun disable(requireAccess: () -> Unit = {}) {
        check(!secondary)
        dataStore.edit {
            requireAccess()
            it.remove(ENABLED)
        }
    }

    private suspend fun store(pin: String, other: Boolean, setup: Boolean, requireAccess: () -> Unit = {}) {
        require(pin.length == 4 && pin.all { it in '0'..'9' })

        val bytes = pin.toByteArray()
        try {
            val alias = if (other) SECONDARY_ALIAS else PIN_ALIAS
            val key = if (other) SECONDARY_PIN else PIN_KEY
            val encrypted = cryptoManager.encrypt(alias, bytes)
            val encoded = Base64.getEncoder().encodeToString(encrypted.iv + encrypted.cipherText)

            dataStore.edit { prefs ->
                if (other) check(prefs[PIN_KEY] != null)
                if (setup) check(prefs[SECONDARY_PIN] == null)

                val opposite = if (other) prefs[PIN_KEY] else prefs[SECONDARY_PIN]
                val oppositeAlias = if (other) PIN_ALIAS else SECONDARY_ALIAS
                require(opposite == null || !matches(opposite, pin, oppositeAlias)) { "PIN conflict" }

                requireAccess()
                prefs[key] = encoded
                if (setup) prefs[ENABLED] = true

                prefs.remove(FAILURES)
                prefs.remove(RETRY_AT)
            }
        } finally {
            bytes.fill(0)
        }
    }

    override suspend fun validatePin(pin: String): Boolean = verify(pin, allowSwitch = false) == PinMatch.Current

    override suspend fun login(pin: String): PinMatch = verify(pin, allowSwitch = true)

    private suspend fun verify(
        pin: String,
        allowSwitch: Boolean,
        reactivate: Boolean = false,
        requireAccess: () -> Unit = {},
    ): PinMatch {
        var match = PinMatch.Denied
        var waitMillis = 0L

        // DataStore сериализует попытки из входа и настроек, в том числе после перезапуска.
        dataStore.edit { prefs ->
            val saved = checkNotNull(prefs[PIN_KEY])
            val now = System.currentTimeMillis()

            activeDelay(prefs, now)?.let {
                waitMillis = it
                return@edit
            }

            match = identifyPin(pin, saved, prefs, allowSwitch, reactivate)
            if (match == PinMatch.Denied) {
                waitMillis = recordFailedAttempt(prefs, now)
                return@edit
            }

            requireAccess()
            if (reactivate) prefs[ENABLED] = true
            prefs.remove(FAILURES)
            prefs.remove(RETRY_AT)
        }

        if (waitMillis > 0) throw PinRetryAfter(((waitMillis + 999) / 1_000).toInt())

        return match
    }

    private fun activeDelay(prefs: MutablePreferences, now: Long): Long? {
        val retryAt = prefs[RETRY_AT] ?: 0L
        if (retryAt <= now) return null

        val remaining = retryAt - now
        val delayMillis = remaining.coerceAtMost(MAX_DELAY_MS)
        if (remaining > MAX_DELAY_MS) prefs[RETRY_AT] = now + delayMillis

        return delayMillis
    }

    private fun identifyPin(
        pin: String,
        saved: String,
        prefs: Preferences,
        allowSwitch: Boolean,
        reactivate: Boolean,
    ): PinMatch {
        val primaryMatch = matches(saved, pin, PIN_ALIAS)
        val secondaryMatch = !primaryMatch &&
            (prefs[ENABLED] == true || reactivate) &&
            matches(checkNotNull(prefs[SECONDARY_PIN]), pin, SECONDARY_ALIAS)
        val currentMatch = if (secondary) secondaryMatch else primaryMatch

        return when {
            reactivate && secondaryMatch -> PinMatch.Other
            reactivate -> PinMatch.Denied
            currentMatch -> PinMatch.Current
            allowSwitch && (primaryMatch || secondaryMatch) -> PinMatch.Other
            else -> PinMatch.Denied
        }
    }

    private fun recordFailedAttempt(prefs: MutablePreferences, now: Long): Long {
        val failures = ((prefs[FAILURES] ?: 0) + 1).coerceAtMost(MAX_FAILURES)
        prefs[FAILURES] = failures
        if (failures < FREE_ATTEMPTS) return 0L

        val delayMillis = (30_000L shl (failures - FREE_ATTEMPTS)).coerceAtMost(MAX_DELAY_MS)
        prefs[RETRY_AT] = now + delayMillis

        return delayMillis
    }

    private fun matches(encoded: String, pin: String, alias: String): Boolean {
        val data = Base64.getDecoder().decode(encoded)
        val iv = data.copyOfRange(0, GCM_IV_SIZE)
        val decrypted = cryptoManager.decrypt(alias, iv, data.copyOfRange(GCM_IV_SIZE, data.size))
        val entered = pin.toByteArray()

        return try {
            MessageDigest.isEqual(decrypted, entered)
        } finally {
            decrypted.fill(0)
            entered.fill(0)
        }
    }

    override suspend fun clearPin() {
        dataStore.edit { prefs ->
            check(!secondary && prefs[SECONDARY_PIN] == null)
            prefs.remove(PIN_KEY)
            prefs.remove(FAILURES)
            prefs.remove(RETRY_AT)
        }
        cryptoManager.deleteKey(PIN_ALIAS)
    }

    private companion object {
        val SECONDARY_PIN = stringPreferencesKey("secondary_pin_encrypted")
        val ENABLED = booleanPreferencesKey("secondary_enabled")
        const val SECONDARY_ALIAS = "secondary_pin_key"
        val PIN_KEY = stringPreferencesKey("pin_encrypted")
        val FAILURES = intPreferencesKey("pin_failures")
        val RETRY_AT = longPreferencesKey("pin_retry_at")
        const val PIN_ALIAS = "pin_encryption_key"
        const val GCM_IV_SIZE = 12
        const val FREE_ATTEMPTS = 5
        const val MAX_FAILURES = 9
        const val MAX_DELAY_MS = 300_000L
    }
}
