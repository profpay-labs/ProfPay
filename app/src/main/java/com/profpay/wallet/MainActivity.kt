package com.profpay.wallet

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.rememberNavController
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.data.transfer.service.HistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.initializer.AppInitializer
import com.profpay.wallet.initializer.AppLifecycleObserver
import com.profpay.wallet.initializer.MarketSync
import com.profpay.wallet.presentation.ui.navigation.AppNavHost
import com.profpay.wallet.presentation.ui.screens.rememberSplashScreen
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.pinlock.PinLockViewModel
import com.profpay.wallet.presentation.viewmodel.settings.ThemeState
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Main Activity приложения.
 * Отвечает за:
 * - Инициализацию приложения
 * - Управление темой
 * - Lifecycle наблюдение (блокировка приложения)
 * - Запуск локального интерфейса и сетевой синхронизации
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var appInitializer: AppInitializer

    @Inject
    lateinit var networkMonitor: NetworkMonitor

    @Inject
    lateinit var appLockManager: AppLockManager

    @Inject lateinit var history: HistorySync
    @Inject lateinit var wallets: ActiveWalletManager

    private val pinLockViewModel: PinLockViewModel by viewModels()
    @Inject lateinit var market: MarketSync
    private var ready by mutableStateOf(false)

    @RequiresApi(Build.VERSION_CODES.S)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setupLifecycleObserver()
        enableEdgeToEdge()
        setContent { MainContent() }

        lifecycleScope.launch {
            launchApp()
        }
    }

    private fun setupLifecycleObserver() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            AppLifecycleObserver(
                onAppForegrounded = { pinLockViewModel.checkPinState() },
                onAppBackgrounded = {
                    appLockManager.lock()
                },
            ),
        )
    }

    private suspend fun launchApp() {
        wallets.restoreSelection()
        appInitializer.initialize()
        ready = true

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    networkMonitor.isConnected.collectLatest { online ->
                        if (online) coroutineScope {
                            launch { appInitializer.registerDevice() }
                            market.refresh()
                        }
                    }
                }

                combine(
                    wallets.activeWalletIdFlow,
                    appLockManager.isLocked,
                    networkMonitor.isConnected,
                ) { id, locked, online ->
                    id.takeIf { online && it > 0 && (!locked || !appLockManager.shouldLock()) }
                }.distinctUntilChanged().collectLatest { id ->
                    if (id != null) withContext(Dispatchers.IO) { history.observe(id) }
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @Composable
    private fun MainContent() {
        ThemedContent { isDarkTheme ->
            WalletNavigationBottomBarTheme(activity = this, isDarkTheme = isDarkTheme) {
                val splash = rememberSplashScreen()

                if (ready) {
                    AppNavHost(rememberNavController(), networkMonitor, splash)
                } else {
                    splash()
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
