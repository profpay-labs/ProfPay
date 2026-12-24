package com.profpay.feature.transfer.presentation.details.aml

import android.content.ContentUris
import android.graphics.pdf.PdfDocument
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmlPdfTest {
    @Test
    fun savedPdfMatchesDownloadedBytes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val document = PdfDocument()
        val bytes = try {
            val info = PdfDocument.PageInfo.Builder(100, 100, 1).create()
            document.finishPage(document.startPage(info))
            ByteArrayOutputStream().also { document.writeTo(it) }.toByteArray()
        } finally {
            document.close()
        }

        assertNull(savePdfToDownloads(context, byteArrayOf(), "empty-test"))
        val uri = requireNotNull(savePdfToDownloads(context, bytes, "receipt-test"))
        try {
            assertEquals("application/pdf", resolver.getType(uri))
            assertArrayEquals(bytes, resolver.openInputStream(uri)?.use { it.readBytes() })
        } finally {
            resolver.delete(uri, null, null)
        }
    }

    @Test
    fun cancellationAtPdfHandoffRemovesThePublishedFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val id = UUID.randomUUID().toString()
        var checks = 0

        val saving = launch(start = CoroutineStart.LAZY) {
            savePdfToDownloads(context, byteArrayOf(1, 2, 3), id) {
                if (++checks == 3) cancel()
                true
            }
        }
        saving.start()
        saving.join()

        assertTrue(saving.isCancelled)
        assertEquals(3, checks)

        val downloads = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val leftovers = requireNotNull(resolver.query(
            downloads,
            arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME} = ?",
            arrayOf("aml_$id.pdf"),
            null,
        )).use { rows ->
            buildList {
                while (rows.moveToNext()) add(ContentUris.withAppendedId(downloads, rows.getLong(0)))
            }
        }
        leftovers.forEach { resolver.delete(it, null, null) }

        assertTrue(leftovers.isEmpty())
    }

    @Test
    fun pdfIsDiscardedWhenTheSessionEndsDuringSaving() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = UUID.randomUUID().toString()
        var checks = 0

        val uri = savePdfToDownloads(context, byteArrayOf(1, 2, 3), id) {
            ++checks == 1
        }

        assertNull(uri)
        assertEquals(2, checks)
        val name = MediaStore.Downloads.DISPLAY_NAME
        context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(name),
            "$name = ?",
            arrayOf("aml_$id.pdf"),
            null,
        ).use { cursor ->
            assertEquals(0, checkNotNull(cursor).count)
        }
    }
}
