package com.profpay.wallet.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.profpay.core.crypto.WalletFile
import com.profpay.core.crypto.util.ByteUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject

internal class WrongDrive : IOException()
internal class DriveBackupDestinationUnavailable(cause: Throwable? = null) : IOException(cause)

internal class BackupDocuments @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver = context.contentResolver
    private val permissions = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    fun isDrive(uri: Uri): Boolean {
        require(uri.scheme == "content")
        val provider = context.packageManager.resolveContentProvider(requireNotNull(uri.authority), 0)

        return provider?.packageName == "com.google.android.apps.docs"
    }

    fun remember(uri: Uri) {
        if (!isDrive(uri)) throw WrongDrive()
        resolver.takePersistableUriPermission(uri, permissions)
        check(hasAccess(uri))
    }

    fun hasAccess(uri: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission }

    fun release(uri: Uri) {
        val grant = resolver.persistedUriPermissions.firstOrNull { it.uri == uri } ?: return
        val read = if (grant.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0
        val write = if (grant.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0

        resolver.releasePersistableUriPermission(uri, read or write)
    }

    fun read(uri: Uri): ByteArray {
        require(uri.scheme == "content")
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        val stream = resolver.openInputStream(uri) ?: throw IOException("Document unavailable")
        stream.use {
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                require(count > 0 && result.size() + count <= WalletFile.maxSize)
                result.write(buffer, 0, count)
            }
        }

        return result.toByteArray()
    }

    fun write(uri: Uri, bytes: ByteArray, previous: String? = null) {
        require(uri.scheme == "content")
        if (previous != null) {
            // Не перезаписываем документ, который пользователь успел заменить вне приложения.
            check(fingerprint(read(uri)) == previous)
        }

        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("Document not writable")
        stream.use { it.write(bytes) }
        val written = read(uri)
        if (WalletFile.isIncompleteCopyOf(written, bytes)) throw IOException("Backup write is incomplete")

        check(written.contentEquals(bytes))
    }

    fun fingerprint(bytes: ByteArray): String = ByteUtils.toHex(MessageDigest.getInstance("SHA-256").digest(bytes))
}
