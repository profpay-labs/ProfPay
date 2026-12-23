package com.profpay.wallet.presentation.ui.connection

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.model.ProfileRestoreState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.feature.auth.presentation.SessionGate
import com.profpay.feature.settings.presentation.security.recovery.ProfileRecoveryFileRoute
import com.profpay.feature.settings.security.recovery.ProfileRecovery
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class ProfileRecoveryFileRouteTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun pickerSurvivesQuickReturnAndRejectsResultAfterWalletChange() {
        val picker = RecordingPicker()
        val selection = MutableStateFlow(ActiveWalletManager.Selection(1L))
        val wallets = Mockito.mock(ActiveWalletManager::class.java)
        Mockito.`when`(wallets.activeWalletSelection).thenReturn(selection)

        val lock = AppLockManager(Mockito.mock(PinManager::class.java)).apply { unlock() }
        val recovery = ProfileRecovery(
            appState = Mockito.mock(AppStateRepository::class.java),
            restore = Mockito.mock(ProfileRecovery.Synchronizer::class.java),
            file = ProfileRecoveryFile(Dispatchers.IO),
            network = NetworkMonitor(compose.activity.applicationContext),
            lock = lock,
            wallets = wallets,
            history = Mockito.mock(WalletHistorySync::class.java),
            documentAccess = WalletDocumentAccess(wallets, lock),
        )
        var unlocked by mutableStateOf(true)
        var dark by mutableStateOf(false)

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                    SessionGate(unlocked, challenge = { Text("Проверка PIN") }) {
                        ProfileRecoveryFileRoute(recovery, ProfileRestoreState.DeviceApproval, unlocked) { open ->
                            Button(onClick = open) { Text("Выбрать файл") }
                        }
                    }
                }
            }
        }

        val choose = compose.onNodeWithText("Выбрать файл")
        val password = compose.onNodeWithText("Пароль от файла")

        choose.performClick()
        compose.runOnIdle {
            lock.onBackground()
            unlocked = false
            picker.deliver()
        }
        password.assertDoesNotExist()

        compose.runOnIdle {
            lock.onForeground(SystemClock.elapsedRealtime(), deviceUnlocked = true)
            unlocked = !lock.isLocked.value
            dark = true
        }
        password.assertIsDisplayed()
        compose.onNodeWithContentDescription("Закрыть").performClick()

        choose.performClick()
        compose.runOnIdle {
            selection.value = ActiveWalletManager.Selection(2L)
            picker.deliver()
        }
        password.assertDoesNotExist()
        choose.assertIsDisplayed()
    }

    private class RecordingPicker : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = this

        private var pendingRequestCode: Int? = null

        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            pendingRequestCode = requestCode
        }

        fun deliver() {
            val requestCode = checkNotNull(pendingRequestCode)
            pendingRequestCode = null

            dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(Uri.EMPTY))
        }
    }
}
