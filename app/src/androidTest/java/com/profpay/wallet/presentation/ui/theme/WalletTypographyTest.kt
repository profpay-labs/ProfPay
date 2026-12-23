package com.profpay.wallet.presentation.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.feature.wallet.presentation.management.WalletManagementScreen
import com.profpay.feature.wallet.presentation.systemtrx.SystemTrxScreen
import com.profpay.wallet.presentation.ui.components.custom.SwipeStyle
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WalletTypographyTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun changingDigitsKeepsBalancesAndTransactionAmountsAligned() {
        lateinit var typography: Typography
        lateinit var measurer: TextMeasurer

        compose.setContent {
            WalletTheme(isDarkTheme = false) {
                typography = MaterialTheme.typography
                measurer = rememberTextMeasurer()
            }
        }

        compose.runOnIdle {
            val styles = listOf(typography.displayMedium, typography.bodyLarge, typography.bodySmall, typography.labelSmall)

            for (style in styles) {
                val widths = ('0'..'9').map { digit ->
                    val amount = "${digit.toString().repeat(4)},00 $"
                    measurer.measure(amount, style).size.width
                }

                assertEquals("Ширина суммы при размере ${style.fontSize}", 1, widths.distinct().size)
            }
        }
    }

    @Test
    fun narrowCardsAndSwipeKeepAllDigitsAndWordsWithLargeTextInBothThemes() {
        val name = "Мой запасной кошелёк"
        val balance = "1\u00A0234\u00A0567\u00A0890,123456"
        val action = "Объединить профили"
        var dark by mutableStateOf(false)

        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 1.6f)
            CompositionLocalProvider(LocalDensity provides density) {
                WalletTheme(dark) {
                    Column(Modifier.width(288.dp).verticalScroll(rememberScrollState())) {
                        WalletManagementScreen<Unit>(
                            wallets = listOf(WalletProfileSummary(1, name)),
                            currentId = 1L,
                            bottomPadding = 0.dp,
                            onCreate = {},
                            onRecover = {},
                            onSelect = {},
                            onRename = { _, _ -> },
                            onDelete = {},
                            seedAccessForWallet = { null },
                            allowsSeed = { false },
                            loadSeed = { null },
                            modifier = Modifier.height(300.dp),
                            header = {},
                        )

                        SystemTrxScreen(
                            address = "TExampleAddress",
                            balanceSun = 1_234_567_890_123_456L.toBigInteger(),
                            bottomPadding = 0.dp,
                            backupMode = null,
                            onCopy = {},
                            onShare = {},
                            onHistory = {},
                            onReissue = null,
                            onSaveBackup = {},
                            onOpenBackup = {},
                            onCreate = {},
                            modifier = Modifier.height(245.dp),
                            header = {},
                        )

                        SwipeToConfirm(
                            enabled = true,
                            label = action,
                            actionDescription = action,
                            style = SwipeStyle.CompactPrimary,
                            onConfirm = {},
                            onAccessibleConfirm = {},
                        )
                    }
                }
            }
        }

        val labels = listOf(name, "$balance TRX", action)
        val lightLayout = labels.map(::checkFullText)
        assertTrue(lightLayout.first().lineCount > 1)

        compose.runOnIdle { dark = true }
        val darkLayout = labels.map(::checkFullText)
        assertEquals(lightLayout.map { it.size }, darkLayout.map { it.size })
    }

    private fun checkFullText(label: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose
            .onNodeWithText(label, useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        val layout = layouts.single()
        assertFalse(label, layout.hasVisualOverflow)
        assertEquals(label, label.length, layout.getLineEnd(layout.lineCount - 1, visibleEnd = true))

        return layout
    }
}
