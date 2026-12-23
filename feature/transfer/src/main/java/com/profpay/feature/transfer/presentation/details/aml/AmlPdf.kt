package com.profpay.feature.transfer.presentation.details.aml

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

internal suspend fun savePdfToDownloads(
    context: Context,
    pdfBytes: ByteArray,
    txId: String,
    canSave: () -> Boolean = { true },
): Uri? =
    withContext(Dispatchers.IO) {
        if (pdfBytes.isEmpty() || !canSave()) return@withContext null

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "aml_$txId.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        try {
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            var saved = false
            try {
                val stream = resolver.openOutputStream(uri) ?: throw IOException("Не удалось открыть PDF для записи")
                stream.use { it.write(pdfBytes) }

                ensureActive()
                if (!canSave()) return@withContext null

                val ready = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                if (resolver.update(uri, ready, null, null) == 0) return@withContext null
                ensureActive()

                saved = canSave()
                uri.takeIf { saved }
            } finally {
                if (!saved) resolver.delete(uri, null, null)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

internal fun openPdfFile(context: Context, uri: Uri, messages: WalletMessages) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (_: ActivityNotFoundException) {
            messages.signal("Отчёт AML", "Откройте PDF из папки «Загрузки»")
        }
    }
}
