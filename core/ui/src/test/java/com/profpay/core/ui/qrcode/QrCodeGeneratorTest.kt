package com.profpay.core.ui.qrcode

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrCodeGeneratorTest {
    private val address = "TDMcW3UC977JVo1UzgCQWEADiFjkiFJU97"
    private val foreground = 0xFF0B1C39.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun addressSurvivesCoveringTheCentralNineModules() {
        for (size in listOf(205, 410, 615)) {
            val pixels = requireNotNull(qrCodePixels(address, size, foreground, white, ErrorCorrectionLevel.H))
            val module = size / 41
            val start = 16 * module
            val end = 25 * module

            for (row in start until end) {
                pixels.fill(white, row * size + start, row * size + end)
            }

            val source = RGBLuminanceSource(size, size, pixels)
            val result = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)))
            assertEquals(address, result.text)
            assertEquals("H", result.resultMetadata[ResultMetadataType.ERROR_CORRECTION_LEVEL])
        }
    }

    @Test
    fun emptyOrUndersizedCodeDoesNotProduceACroppedAddress() {
        assertNull(qrCodePixels("  ", 410, foreground, white, ErrorCorrectionLevel.H))
        assertNull(qrCodePixels(address, 40, foreground, white, ErrorCorrectionLevel.H))
    }
}
