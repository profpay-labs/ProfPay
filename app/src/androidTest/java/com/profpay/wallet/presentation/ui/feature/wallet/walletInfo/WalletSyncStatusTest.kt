package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.domain.transfer.model.SyncFreshness
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.feature.home.presentation.WalletPartialAlert
import com.profpay.feature.home.presentation.components.HomeBalance
import com.profpay.feature.home.presentation.components.WalletSyncStatus
import com.profpay.feature.transfer.presentation.model.TransferErrorMapper
import com.profpay.wallet.presentation.connection.ConnectionHost
import com.profpay.wallet.presentation.connection.LocalConnection
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.math.BigInteger
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WalletSyncStatusTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun eachStatusKeepsItsOwnTimeAndWarningInBothThemes() {
        val historyTime = 1_797_382_800_000L
        val balanceTime = historyTime + 60_000
        val reserveTime = balanceTime + 60_000
        val synced = WalletHistoryStatus(
            history = SyncFreshness(historyTime),
            balances = SyncFreshness(balanceTime),
            reserve = SyncFreshness(reserveTime),
        )
        var state by mutableStateOf(synced)
        var dark by mutableStateOf(false)
        var connection by mutableStateOf(ConnectionState())
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(connection, onRetry = {}) {
                    Box(Modifier.width(350.dp).testTag("balance")) {
                        HomeBalance(state, BigInteger.valueOf(342_560_000), 1.25, {}, {})
                    }
                }
            }
        }

        for (isDark in listOf(false, true)) {
            compose.runOnIdle {
                dark = isDark
                connection = ConnectionState()
                state = synced.copy(history = SyncFreshness(historyTime, unavailable = true))
            }
            assertStatus("История · Не обновлено", historyTime)
            assertStatus("Балансы", balanceTime)
            assertStatus("Системный TRX", reserveTime)

            compose.runOnIdle { state = synced.copy(balances = SyncFreshness(balanceTime, unavailable = true)) }
            assertStatus("История", historyTime)
            assertStatus("Балансы · Не обновлено", balanceTime)
            assertStatus("Системный TRX", reserveTime)

            compose.runOnIdle {
                state = synced.copy(reserve = SyncFreshness(reserveTime, unavailable = true))
                connection = ConnectionState(internet = false)
            }
            assertStatus("История", historyTime)
            assertStatus("Балансы", balanceTime)
            assertStatus("Системный TRX · Не обновлено", reserveTime)
            capture(if (isDark) "sync-dark.png" else "sync-light.png")
        }
    }

    private fun assertStatus(label: String, timestamp: Long) {
        val time = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))

        compose.onNode(hasText("$label · ", substring = true) and hasText(time, substring = true)).assertIsDisplayed()

        if (!label.endsWith("Не обновлено")) {
            compose.onNodeWithText("$label · Не обновлено", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun historyAndBalanceWarningsLeaveOtherActionsAvailable() {
        var opened = 0
        var state by mutableStateOf(WalletHistoryStatus(history = SyncFreshness(unavailable = true)))
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                ConnectionHost(ConnectionState(), onRetry = {}) {
                    Column {
                        val connection = LocalConnection.current
                        WalletSyncStatus(state, MaterialTheme.colorScheme.onSurface)
                        TextButton(onClick = { connection.whenOnline { opened++ } }) { Text("Перейти к переводу") }
                    }
                }
            }
        }

        compose.onNodeWithText("История · Не обновлено").assertIsDisplayed()
        compose.onNodeWithText("Перейти к переводу").performClick()

        compose.runOnIdle { state = WalletHistoryStatus(balances = SyncFreshness(unavailable = true)) }
        compose.onNodeWithText("Балансы · Не обновлено").assertIsDisplayed()
        compose.onNodeWithText("Перейти к переводу").performClick()
        compose.runOnIdle { assertEquals(2, opened) }
    }

    @Test
    fun partialPaymentNeedsAnAcknowledgement() {
        var acknowledged: String? = null
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                WalletPartialAlert(
                    WalletHistoryStatus(partial = TransferOutcome.ONLY_COMMISSION, requestId = "request"),
                    describe = { TransferErrorMapper.previous(it).message },
                    onAcknowledged = { acknowledged = it },
                )
            }
        }
        compose.onNodeWithText("Списана только комиссия.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()
        compose.runOnIdle { assertEquals("request", acknowledged) }
    }

    private fun capture(name: String) {
        val image = compose.onNodeWithTag("balance").captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, name).outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
