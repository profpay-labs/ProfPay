package com.profpay.core.security

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.di.DataStoreModule
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.core.security.profile.ProfileHandoff
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.PinRetryAfter
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class SecondaryAccessTestProvider : ContentProvider() {
    private val stores = mutableMapOf<String, DataStore<Preferences>>()

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle = runBlocking {
        check(WalletSpace.current == WalletSpace.Secondary)
        val fixture = UUID.fromString(checkNotNull(arg)).toString()
        val scopedContext = accessTestContext(checkNotNull(context), fixture)
        val access = synchronized(stores) {
            stores.getOrPut(fixture) { DataStoreModule.access(scopedContext) }
        }
        val pins = PinManagerImpl(access, KeystoreCryptoManager())
        val input = checkNotNull(extras)
        val pin = checkNotNull(input.getString("pin"))

        when (method) {
            "throttle" -> {
                val blocked = runCatching { pins.login(pin) }.exceptionOrNull() is PinRetryAfter
                val failures = access.data.first()[intPreferencesKey("pin_failures")] ?: 0

                Bundle().apply {
                    putBoolean("blocked", blocked)
                    putInt("failures", failures)
                }
            }

            "unlock" -> {
                val ticket = checkNotNull(input.getString("ticket"))
                val handoff = ProfileHandoff(access)
                val accepted = handoff.consume(WalletSpace.Secondary, ticket)
                val reused = handoff.consume(WalletSpace.Secondary, ticket)
                val pinMatch = pins.login(pin)

                val profileStore = DataStoreModule.provideDataStore(scopedContext, access)
                profileStore.edit { it[stringPreferencesKey("test_space")] = "secondary" }

                Bundle().apply {
                    putBoolean("accepted", accepted)
                    putBoolean("reused", reused)
                    putBoolean("currentPin", pinMatch == PinMatch.Current)
                    putBoolean("privateSpace", EmergencyPrivacy.active(scopedContext))
                }
            }

            else -> error("Unknown access test operation")
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = throw UnsupportedOperationException()

    override fun getType(uri: Uri): String? = throw UnsupportedOperationException()

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException()
}

internal fun accessTestContext(context: Context, fixture: String): Context = object : ContextWrapper(context) {
    override fun getFilesDir(): File = File(context.cacheDir, fixture)

    override fun getNoBackupFilesDir(): File = File(filesDir, "no-backup")
}
