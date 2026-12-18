package com.profpay.core.ui.qrcode

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Генерирует QR-код как Bitmap с использованием цветов Material Theme.
 *
 * @param text текст для кодирования
 * @param size размер QR-кода в пикселях
 * @param foregroundColor цвет QR-модулей (по умолчанию primary)
 * @param backgroundColor цвет фона (по умолчанию onPrimary)
 * @return State<Bitmap?> — QR-код или null при ошибке
 */
@Composable
fun rememberQrCodeBitmap(
    text: String,
    size: Int = 400,
    foregroundColor: Color = MaterialTheme.colorScheme.primary,
    backgroundColor: Color = MaterialTheme.colorScheme.onPrimary,
): State<Bitmap?> {
    val bitmapState = remember { mutableStateOf<Bitmap?>(null) }

    val fgArgb = foregroundColor.toArgb()
    val bgArgb = backgroundColor.toArgb()

    LaunchedEffect(text, fgArgb, bgArgb) {
        // Не генерируем QR-код для пустого текста
        bitmapState.value = if (text.isBlank()) {
            null
        } else {
            generateQrCodeBitmap(text, size, fgArgb, bgArgb)
        }
    }

    return bitmapState
}

suspend fun generateQrCodeBitmap(
    text: String,
    size: Int,
    foregroundArgb: Int,
    backgroundArgb: Int,
    correction: ErrorCorrectionLevel = ErrorCorrectionLevel.L,
): Bitmap? = withContext(Dispatchers.Default) {
    val pixels = qrCodePixels(text, size, foregroundArgb, backgroundArgb, correction) ?: return@withContext null
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

internal fun qrCodePixels(
    text: String,
    size: Int,
    foregroundArgb: Int,
    backgroundArgb: Int,
    correction: ErrorCorrectionLevel,
): IntArray? {
    if (text.isBlank() || size <= 0) return null

    val matrix = try {
        QRCodeWriter().encode(
            text,
            BarcodeFormat.QR_CODE,
            size,
            size,
            mapOf(EncodeHintType.ERROR_CORRECTION to correction, EncodeHintType.MARGIN to 4),
        )
    } catch (_: WriterException) {
        return null
    }

    // ZXing увеличивает слишком маленькую матрицу. Обрезать её до запрошенного размера нельзя.
    if (matrix.width != size || matrix.height != size) return null

    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        for (x in 0 until size) {
            pixels[y * size + x] = if (matrix[x, y]) foregroundArgb else backgroundArgb
        }
    }
    return pixels
}
