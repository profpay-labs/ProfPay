package com.profpay.core.security.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesSerializer
import com.profpay.core.common.WalletSpace
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okio.buffer
import okio.sink
import okio.source
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    private const val ORIGINAL = "secure_prefs.preferences_pb"

    // Сохраняем путь и protobuf-формат существующих установок, включая счётчик попыток.
    @Provides
    @Singleton
    @Named("access")
    fun access(@ApplicationContext context: Context): DataStore<Preferences> =
        MultiProcessDataStoreFactory.create(serializer = AccessSerializer) {
            File(context.filesDir, ORIGINAL)
        }

    @Provides
    @Singleton
    fun provideDataStore(
        @ApplicationContext context: Context,
        @Named("access") original: DataStore<Preferences>,
    ): DataStore<Preferences> {
        val space = WalletSpace.fromContext(context)
        if (space == WalletSpace.Primary) return original

        return PreferenceDataStoreFactory.create { File(context.filesDir, space.storageName(ORIGINAL)) }
    }

    private object AccessSerializer : Serializer<Preferences> {
        override val defaultValue = PreferencesSerializer.defaultValue

        override suspend fun readFrom(input: InputStream) = PreferencesSerializer.readFrom(input.source().buffer())

        override suspend fun writeTo(t: Preferences, output: OutputStream) {
            val sink = output.sink().buffer()
            PreferencesSerializer.writeTo(t, sink)
            sink.flush()
        }
    }
}
