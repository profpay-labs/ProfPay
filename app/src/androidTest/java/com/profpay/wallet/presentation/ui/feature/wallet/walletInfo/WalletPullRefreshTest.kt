package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.transfer.model.SyncFreshness
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.feature.home.presentation.components.HomeBalance
import com.profpay.feature.home.presentation.components.WalletPullRefresh
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WalletPullRefreshTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var refreshing by mutableStateOf(false)
    private var requests = 0
    private val feedback = mutableListOf<HapticFeedbackType>()
    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            feedback += hapticFeedbackType
        }
    }

    private fun showWallet(firstItem: Int = 0, dark: Boolean = false) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    CustomScaffoldWallet(headerHeight = 355.dp) {
                        CustomTopAppBar("Мой кошелёк", onWalletClick = {}, showNetwork = true)
                        WalletPullRefresh(refreshing, onRefresh = {
                            requests++
                            refreshing = true
                            true
                        }) {
                            HomeBalance(
                                WalletHistoryStatus(balances = SyncFreshness(1797382800000L)), BigInteger.valueOf(342_560_000), 1.25, {}, {},
                            )
                            HorizontalPager(rememberPagerState { 2 }, Modifier.testTag("pages")) { page ->
                                if (page == 0) {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        state = rememberLazyListState(firstItem),
                                    ) {
                                        items(35) { index -> Text("Запись $index", Modifier.height(60.dp)) }
                                    }
                                } else {
                                    Box(Modifier.fillMaxSize()) { Text("История") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun balanceTop() = compose.onNodeWithText("Общий баланс").fetchSemanticsNode().boundsInRoot.top

    @Test
    fun thresholdRefreshesBeforeReleaseAndOnlyOnceUntilCompletion() = checkRefresh(dark = false)

    @Test
    fun darkWalletAnimatesTheSameGesture() = checkRefresh(dark = true)

    private fun checkRefresh(dark: Boolean) {
        showWallet(dark = dark)
        val initial = balanceTop()
        val card = compose.onNodeWithText("Общий баланс")

        card.performTouchInput {
            down(center)
            moveBy(Offset(0f, 60.dp.toPx()))
        }
        compose.waitForIdle()
        assertTrue(balanceTop() > initial)
        assertEquals(0, requests)
        assertTrue(feedback.isEmpty())

        val indicator = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        val progress = indicator.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertTrue(progress.current > 0f && progress.current < 1f)

        val spinner = compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
        compose.mainClock.autoAdvance = false
        try {
            card.performTouchInput { moveBy(Offset(0f, 80.dp.toPx())) }
            compose.mainClock.advanceTimeBy(480)
            spinner.assertIsDisplayed()
            assertEquals(1, requests)
            assertEquals(1, feedback.size)

            val before = spinner.captureToImage().asAndroidBitmap()
            compose.mainClock.advanceTimeBy(240)
            assertFalse(before.sameAs(spinner.captureToImage().asAndroidBitmap()))
            captureHeader(dark)
        } finally {
            compose.mainClock.autoAdvance = true
        }

        card.performTouchInput {
            moveBy(Offset(0f, 20.dp.toPx()))
            up()
            down(center)
            moveBy(Offset(0f, 150.dp.toPx()))
            up()
        }
        compose.runOnIdle {
            assertEquals(1, requests)
            assertEquals(1, feedback.size)
            refreshing = false
        }
        indicator.assertDoesNotExist()
        assertEquals(initial, balanceTop(), 1f)
    }

    private fun captureHeader(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        val height = compose.onNodeWithTag("pages").fetchSemanticsNode().boundsInRoot.top.toInt()
        val record = InstrumentationRegistry.getArguments().getString("screenshots") == "true"

        repeat(if (record) 45 else 1) { frame ->
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            val header = Bitmap.createBitmap(image, 0, 0, image.width, height)
            File(compose.activity.cacheDir, "balance-refresh-$theme-$frame.png").outputStream().use {
                check(header.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            header.recycle()
            image.recycle()
            if (record) compose.mainClock.advanceTimeBy(32)
        }
    }

    @Test
    fun shortPullReturnsToRestAndTheNextPullStillWorks() {
        showWallet()
        val initial = balanceTop()
        val list = compose.onNodeWithTag("pages")
        list.performTouchInput {
            down(center)
            moveBy(Offset(0f, 64.dp.toPx()))
            up()
        }
        assertEquals(initial, balanceTop(), 1f)
        assertEquals(0, requests)
        assertTrue(feedback.isEmpty())

        list.performTouchInput {
            down(center)
            moveBy(Offset(0f, 145.dp.toPx()))
            up()
        }
        compose.runOnIdle {
            assertEquals(1, requests)
            assertEquals(1, feedback.size)
        }
    }

    @Test
    fun scrollingHistoryAndSwipingBetweenPagesDoNotRefresh() {
        showWallet(firstItem = 10)
        val list = compose.onNodeWithTag("pages")
        list.performTouchInput {
            down(center)
            moveBy(Offset(0f, 150.dp.toPx()), delayMillis = 200)
            up()
        }
        compose.waitForIdle()
        list.performTouchInput { swipeLeft() }
        compose.onNodeWithText("История").assertIsDisplayed()
        assertEquals(0, requests)
        assertTrue(feedback.isEmpty())
    }
}
