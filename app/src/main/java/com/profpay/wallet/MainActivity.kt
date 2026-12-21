package com.profpay.wallet

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import androidx.navigation.compose.rememberNavController
import com.profpay.core.common.WalletSpace
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.backup.WalletBackups
import com.profpay.wallet.initializer.AppInitializer
import com.profpay.wallet.initializer.MarketSync
import com.profpay.wallet.notification.NotificationOpenViewModel
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.navigation.AppNavHost
import com.profpay.wallet.presentation.ui.screens.rememberSplashScreen
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.pinlock.LockState
import com.profpay.wallet.presentation.viewmodel.pinlock.PinLockViewModel
import com.profpay.wallet.presentation.viewmodel.settings.ThemeState
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel
import com.profpay.wallet.security.EmergencyPrivacy
import com.profpay.wallet.security.EmergencyProtection
import com.profpay.wallet.security.ProfileHandoff
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Main Activity приложения.
 * Отвечает за:
 * - Инициализацию приложения
 * - Управление темой
 * - Lifecycle наблюдение (блокировка приложения)
 * - Запуск локального интерфейса и сетевой синхронизации
 */
@AndroidEntryPoint
open class MainActivity : FragmentActivity() {

    @Inject
    lateinit var appInitializer: AppInitializer

    @Inject
    lateinit var networkMonitor: NetworkMonitor

    @Inject
    lateinit var appLockManager: AppLockManager

    @Inject lateinit var history: WalletHistorySync

    @Inject internal lateinit var backups: dagger.Lazy<WalletBackups>

    @Inject lateinit var wallets: ActiveWalletManager

    @Inject lateinit var market: MarketSync

    @Inject lateinit var handoff: ProfileHandoff

    @Inject lateinit var protection: EmergencyProtection

    private val notifications: NotificationOpenViewModel by viewModels()
    private val pinLockViewModel: PinLockViewModel by viewModels()
    private var ready by mutableStateOf(false)
    private var protectionError by mutableStateOf(false)
    private var stopped = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // SCREEN_OFF — защищённое системное событие. Для него Android не требует флаг экспорта.
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }

        if (savedInstanceState == null) {
            appLockManager.lock()
            acceptNotification(intent)
        }

        enableEdgeToEdge()
        setContent { MainContent() }

        lifecycleScope.launch {
            try {
                launchApp(savedInstanceState == null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                blockUntilRetry()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        acceptNotification(intent)
    }

    private fun acceptNotification(intent: Intent) {
        if (WalletSpace.current != WalletSpace.Primary) return

        notifications.accept(intent, EmergencyPrivacy.active(this), pinLockViewModel::requireNotificationPin)
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) pinLockViewModel.onBackground(screenOff = true)
        }
    }

    override fun onResume() {
        super.onResume()

        if (ready) resumeLogin()
    }

    private fun resumeLogin() {
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        pinLockViewModel.onForeground(SystemClock.elapsedRealtime(), interactive && !locked)
    }

    override fun onStop() {
        stopped = true
        if (!isChangingConfigurations) pinLockViewModel.onBackground()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(screenOffReceiver)
        super.onDestroy()
    }

    private suspend fun launchApp(fresh: Boolean) {
        protection.finishPending()

        val token = if (fresh) intent.getStringExtra(HANDOFF) else null
        intent.removeExtra(HANDOFF)

        wallets.restoreSelection()
        appInitializer.initialize()

        val accepted = token != null &&
            lifecycle.withResumed { !stopped } &&
            handoff.consume(WalletSpace.current, token)

        lifecycle.withResumed {
            val interactive = getSystemService(PowerManager::class.java).isInteractive
            val unlocked = !getSystemService(KeyguardManager::class.java).isKeyguardLocked

            if (accepted && interactive && unlocked && !stopped) {
                pinLockViewModel.acceptHandoff()
            } else {
                resumeLogin()
            }

            ready = true
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                pinLockViewModel.lockState.collectLatest { state ->
                    if (state == LockState.Switching) switchProfile()
                }
            }
        }

        if (WalletSpace.current == WalletSpace.Secondary) {
            lifecycleScope.launch { protection.observeSecondaryWallet() }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    networkMonitor.isConnected.collectLatest { online ->
                        if (online) {
                            coroutineScope {
                                launch { appInitializer.registerDevice() }
                                market.refresh()
                            }
                        }
                    }
                }

                combine(
                    wallets.activeWalletIdFlow,
                    appLockManager.isLocked,
                    networkMonitor.isConnected,
                ) { id, locked, online ->
                    id.takeIf { online && !locked && it > 0 }
                }.distinctUntilChanged().collectLatest { id ->
                    if (id == null) return@collectLatest

                    coroutineScope {
                        if (WalletSpace.current == WalletSpace.Primary) {
                            launch { backups.get().observe() }
                        }
                        withContext(Dispatchers.IO) { history.observe(id) }
                    }
                }
            }
        }
    }

    private suspend fun switchProfile() {
        appLockManager.lock()
        notifications.clearPending()

        val toSecondary = WalletSpace.current == WalletSpace.Primary
        val target = if (toSecondary) WalletSpace.Secondary else WalletSpace.Primary

        try {
            if (toSecondary) protection.trigger()

            val ticket = handoff.issue(target)
            if (pinLockViewModel.lockState.value != LockState.Switching) return

            val destination = if (toSecondary) SecondaryActivity::class.java else MainActivity::class.java
            val next = Intent(this, destination)
                .putExtra(HANDOFF, ticket)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

            startActivity(next)
            finish()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            blockUntilRetry()
        }
    }

    private fun blockUntilRetry() {
        // При частичном удалении сначала завершаем журнал Keystore, затем открываем граф.
        pinLockViewModel.onBackground(screenOff = true)
        ready = false
        protectionError = true
    }

    @Composable
    private fun MainContent() {
        ThemedContent { isDarkTheme ->
            WalletNavigationBottomBarTheme(activity = this, isDarkTheme = isDarkTheme) {
                val splash = rememberSplashScreen()

                if (ready) {
                    AppNavHost(
                        navController = rememberNavController(),
                        networkMonitor = networkMonitor,
                        splash = splash,
                        pinLockViewModel = pinLockViewModel,
                        notifications = notifications,
                    )
                } else {
                    splash()

                    if (protectionError) {
                        PrismError(
                            title = "Не удалось открыть кошелёк",
                            message = "Проверьте доступ к хранилищу устройства и повторите попытку.",
                            actionLabel = "Повторить",
                            onAction = ::recreate,
                            onDismiss = ::finish,
                        )
                    }
                }
            }
        }
    }

    /**
     * Обёртка для применения темы.
     * Загружает настройки темы и передаёт isDarkTheme в content.
     */
    @Composable
    private fun ThemedContent(content: @Composable (isDarkTheme: Boolean) -> Unit) {
        val themeViewModel: ThemeViewModel = hiltViewModel()
        val state by themeViewModel.state.collectAsStateWithLifecycle()
        val isSystemDark = isSystemInDarkTheme()

        // Используем системную тему как fallback при загрузке
        val isDarkTheme = when (val themeState = state) {
            is ThemeState.Loading -> isSystemDark
            is ThemeState.Success -> themeViewModel.isDarkTheme(
                themeState.themeStateResult,
                isSystemDark,
            )
        }

        content(isDarkTheme)
    }
}

class SecondaryActivity : MainActivity()

private const val HANDOFF = "com.profpay.wallet.PROFILE_HANDOFF"
