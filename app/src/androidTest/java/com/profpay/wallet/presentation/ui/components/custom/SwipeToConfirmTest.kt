package com.profpay.wallet.presentation.ui.components.custom

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SwipeToConfirmTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val slider get() = compose.onNodeWithContentDescription("Подтверждение")

    @Test
    fun contractHintPausesOnPressAndResumesOnRelease() = checkHint(dark = false, onGradient = true)

    @Test
    fun transferHintPausesOnPressAndResumesOnRelease() = checkHint(dark = true, onGradient = false)

    private fun checkHint(dark: Boolean, onGradient: Boolean) {
        var enabled by mutableStateOf(false)
        compose.setContent {
            WalletTheme(dark) {
                val colors = MaterialTheme.colorScheme
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(if (onGradient) colors.primary else colors.surface)
                        .padding(17.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SwipeToConfirm(
                        enabled = enabled,
                        label = if (onGradient) "Сдвиньте для создания" else "Сдвиньте для перевода",
                        actionDescription = "Подтверждение",
                        onConfirm = { error("Касание не должно подтверждать операцию") },
                        onAccessibleConfirm = { error("Касание не должно открывать диалог") },
                        style = if (onGradient) SwipeStyle.OnGradient else SwipeStyle.Standard,
                    )
                }
            }
        }

        compose.mainClock.autoAdvance = false
        assertTrue(frame(48).sameAs(frame(320)))

        compose.runOnIdle { enabled = true }
        val start = frame(48)
        assertFalse(start.sameAs(frame(288)))

        slider.performTouchInput { down(Offset(centerY, centerY)) }
        assertTrue(frame(48).sameAs(frame(400)))

        slider.performTouchInput { up() }
        assertFalse(frame(48).sameAs(frame(288)))
        captureCycle(if (dark) "dark" else "light")
    }

    private fun frame(afterMillis: Long): Bitmap {
        compose.mainClock.advanceTimeBy(afterMillis)
        return slider.captureToImage().asAndroidBitmap()
    }

    private fun captureCycle(theme: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        repeat(52) { index ->
            val image = frame(32)
            File(compose.activity.cacheDir, "swipe-$theme-$index.png").outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            image.recycle()
        }
    }
}
