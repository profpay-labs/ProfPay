package com.profpay.wallet.presentation.ui.screens

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.wallet.presentation.startup.rememberSplashScreen
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SplashScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lightPrismStaysVisibleWhenNavigationStarts() = checkSplash(dark = false)

    @Test
    fun darkPrismStaysVisibleWhenNavigationStarts() = checkSplash(dark = true)

    private fun checkSplash(dark: Boolean) {
        var ready by mutableStateOf(false)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val splash = rememberSplashScreen()
                if (ready) {
                    NavHost(rememberNavController(), startDestination = "splash") {
                        composable("splash") { splash() }
                    }
                } else {
                    splash()
                }
            }
        }

        val theme = if (dark) "dark" else "light"
        compose.mainClock.advanceTimeBy(352)
        val assembling = frame("splash-$theme-mid")

        compose.mainClock.advanceTimeBy(700)
        val title = compose.onNodeWithText("ProfPay").assertIsDisplayed().fetchSemanticsNode()
        val finished = frame("splash-$theme")
        assertFalse(assembling.sameAs(finished))
        assertEquals(finished.width * 0.5f, title.boundsInRoot.center.x, 2f)
        assertTrue(title.boundsInRoot.center.y > finished.height * 0.5f)

        val background = finished.getPixel(finished.width * 4 / 5, finished.height * 4 / 5)
        val green = Color.green(background)
        val blue = Color.blue(background)
        assertTrue("Неверная палитра фона", if (dark) green > blue else blue > green)

        compose.runOnIdle { ready = true }
        compose.mainClock.advanceTimeByFrame()
        assertTrue("Навигация перезапустила заставку", finished.sameAs(frame("splash-$theme-nav")))
    }

    private fun frame(name: String): Bitmap {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
            File(compose.activity.cacheDir, "$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        return bitmap
    }
}
