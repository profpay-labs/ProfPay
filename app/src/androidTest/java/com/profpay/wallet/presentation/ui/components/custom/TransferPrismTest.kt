package com.profpay.wallet.presentation.ui.components.custom

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.ui.components.sot.PrismIcon
import com.profpay.core.ui.components.sot.TransferPrism
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransferPrismTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun prismAnimatesInLightTheme() = checkFrames(dark = false)

    @Test
    fun prismAnimatesInDarkTheme() = checkFrames(dark = true)

    private fun checkFrames(dark: Boolean) {
        var reveal by mutableFloatStateOf(0f)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Column {
                    PrismIcon.entries.chunked(3).forEach { icons ->
                        Row {
                            icons.forEach { icon ->
                                TransferPrism(icon, Modifier.size(100.dp).testTag(icon.name)) { reveal }
                            }
                        }
                    }
                }
            }
        }

        compose.mainClock.advanceTimeBy(96)
        val waiting = frame(PrismIcon.Hourglass)
        val shield = frame(PrismIcon.Shield)
        val results = listOf(PrismIcon.Check, PrismIcon.Cross, PrismIcon.Clock)
        val initial = results.associateWith(::frame)
        capture(if (dark) "transfer-prism-dark-start" else "transfer-prism-light-start")

        compose.runOnIdle { reveal = 0.65f }
        compose.mainClock.advanceTimeBy(288)

        assertFalse(waiting.sameAs(frame(PrismIcon.Hourglass)))
        assertTrue(shield.sameAs(frame(PrismIcon.Shield)))
        results.forEach { icon ->
            assertFalse(icon.name, initial.getValue(icon).sameAs(frame(icon)))
        }
        capture(if (dark) "transfer-prism-dark-result" else "transfer-prism-light-result")
    }

    private fun frame(icon: PrismIcon): Bitmap =
        compose.onNodeWithTag(icon.name).captureToImage().asAndroidBitmap()

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val frame = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
