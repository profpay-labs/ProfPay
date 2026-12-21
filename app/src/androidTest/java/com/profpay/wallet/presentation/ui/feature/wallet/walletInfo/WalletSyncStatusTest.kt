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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.wallet.presentation.ui.connection.ConnectionHost
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.math.BigInteger

class WalletSyncStatusTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lastSuccessfulSyncRemainsVisibleOffline() {
        var state by mutableStateOf(WalletHistoryStatus())
        var dark by mutableStateOf(false)
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Box(Modifier.width(350.dp).testTag("balance")) {
                    WalletInfoCardInfoFeature(state, BigInteger.valueOf(342_560_000), 1.25, {}, {})
                }
            }
        }
        compose.onNodeWithText("Синхронизация…").assertIsDisplayed()
        compose.runOnIdle { state = WalletHistoryStatus(1797382800000L) }
        compose.onNodeWithText("Обновлено ", substring = true).assertIsDisplayed()
        capture("sync-light.png")

        compose.runOnIdle { state = state.copy(reserveHistoryUnavailable = true) }
        compose.onNodeWithText("История Системного TRX недоступна", substring = true).assertIsDisplayed()

        compose.runOnIdle {
            dark = true
            state = state.copy(unavailable = true)
        }
        compose.onNodeWithText("История на ", substring = true).assertIsDisplayed()
        capture("sync-dark.png")
    }

    @Test
    fun historyAndBalanceWarningsLeaveOtherActionsAvailable() {
        var opened = 0
        var state by mutableStateOf(WalletHistoryStatus(unavailable = true))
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

        compose.onNodeWithText("Не удалось обновить историю").assertIsDisplayed()
        compose.onNodeWithText("Перейти к переводу").performClick()

        compose.runOnIdle { state = WalletHistoryStatus(balanceUnavailable = true) }
        compose.onNodeWithText("Не удалось обновить балансы").assertIsDisplayed()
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
                    { acknowledged = it },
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
