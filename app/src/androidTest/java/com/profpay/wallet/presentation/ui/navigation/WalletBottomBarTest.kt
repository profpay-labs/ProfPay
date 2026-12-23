package com.profpay.wallet.presentation.ui.navigation

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WalletBottomBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var selected by mutableStateOf(BottomBarTab.Profile)
    private var dark by mutableStateOf(false)
    private val clicks = mutableListOf<BottomBarTab>()
    private var navigationInset = 0
    private var background = 0
    private var contentClicks = 0

    @Test
    fun eachTabHasAnAccessibleNameAndReSelectionReachesNavigation() {
        showBar()

        checkSelection(BottomBarTab.Profile)
        capture("nav-wallet")
        tab(BottomBarTab.Settings).performSemanticsAction(SemanticsActions.OnClick)
        checkSelection(BottomBarTab.Settings)
        capture("nav-settings")
        tab(BottomBarTab.Settings).performSemanticsAction(SemanticsActions.OnClick)
        tab(BottomBarTab.SmartContracts).performSemanticsAction(SemanticsActions.OnClick)
        checkSelection(BottomBarTab.SmartContracts)
        capture("nav-smart")

        compose.runOnIdle {
            assertEquals(
                listOf(BottomBarTab.Settings, BottomBarTab.Settings, BottomBarTab.SmartContracts),
                clicks,
            )
        }
    }

    @Test
    fun expansionPassesThroughIntermediateWidthsAndCanBeInterrupted() {
        showBar()
        val wallet = BottomBarTab.Profile
        val settings = BottomBarTab.Settings
        val smart = BottomBarTab.SmartContracts
        val expanded = bounds(wallet).width
        val collapsed = bounds(settings).width

        compose.mainClock.autoAdvance = false
        try {
            tab(settings).performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeBy(80)
            val growing = bounds(settings).width
            val shrinking = bounds(wallet).width
            assertTrue(growing > collapsed && growing < expanded)
            assertTrue(shrinking > collapsed && shrinking < expanded)
            capture("nav-middle")

            tab(smart).performClick()
            compose.mainClock.advanceTimeBy(48)
            tab(wallet).performClick()
            compose.mainClock.advanceTimeBy(800)
        } finally {
            compose.mainClock.autoAdvance = true
        }

        checkSelection(wallet)
        assertEquals(expanded, bounds(wallet).width, 1f)
        compose.runOnIdle { assertEquals(listOf(settings, smart, wallet), clicks) }
    }

    @Test
    fun changingThemeKeepsSelectedTabAndTouchTargetsInPlace() {
        showBar()

        for (active in BottomBarTab.entries) {
            compose.runOnIdle { dark = false }
            tab(active).performClick()
            checkSelection(active)
            val lightBounds = BottomBarTab.entries.map(::bounds)

            compose.runOnIdle { dark = true }
            checkSelection(active)
            assertEquals(lightBounds, BottomBarTab.entries.map(::bounds))
            capture("nav-dark-${active.name}")
        }
    }

    @Test
    fun panelStaysAboveSystemNavigationInBothThemes() {
        showBar()

        for (isDark in listOf(false, true)) {
            compose.runOnIdle { dark = isDark }
            checkSelection(BottomBarTab.Profile)

            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            val active = bounds(BottomBarTab.Profile)
            assertTrue(active.bottom < image.height - navigationInset)
            assertEquals(background, image.getPixel(0, active.center.y.toInt()))
            assertEquals(background, image.getPixel(image.width / 4, image.height - 2))

            if (isDark) capture("nav-dark")
        }
    }

    @Test
    fun onlyTheFloatingPanelBlocksTouchesOnContent() {
        showBar()

        val active = bounds(BottomBarTab.Profile)
        val inset = with(compose.density) { 3.dp.toPx() }

        compose.onRoot().performTouchInput {
            click(Offset(active.center.x, active.top - inset))
        }
        compose.runOnIdle { assertEquals(0, contentClicks) }

        compose.onRoot().performTouchInput {
            click(Offset(inset * 3, active.center.y))
        }
        compose.runOnIdle { assertEquals(1, contentClicks) }
    }

    private fun showBar() {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val inset = WindowInsets.navigationBars.getBottom(LocalDensity.current)
                val color = MaterialTheme.colorScheme.primaryContainer
                SideEffect {
                    navigationInset = inset
                    background = color.toArgb()
                }

                Scaffold(
                    bottomBar = {
                        WalletBottomBar(selected) {
                            clicks.add(it)
                            selected = it
                        }
                    },
                ) { padding ->
                    Text(
                        selected.title,
                        Modifier.fillMaxSize().background(color).clickable { contentClicks++ }.padding(padding),
                    )
                }
            }
        }
    }

    private fun tab(item: BottomBarTab) = compose.onNodeWithContentDescription(item.title)

    private fun bounds(item: BottomBarTab) = tab(item).fetchSemanticsNode().boundsInRoot

    private fun checkSelection(active: BottomBarTab) {
        val minimum = with(compose.density) { 48.dp.toPx() } - 1f
        var lastEdge = 0f

        for (item in BottomBarTab.entries) {
            val node = tab(item).assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            val area = bounds(item)

            assertTrue(area.height >= minimum && area.width >= minimum)
            assertTrue(area.left >= lastEdge)
            lastEdge = area.right

            if (item == active) {
                node.assertIsSelected()
            } else {
                node.assertIsNotSelected()
                assertTrue(area.width < bounds(active).width)
            }
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureNavigation") != "true") return

        val screenshot = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
