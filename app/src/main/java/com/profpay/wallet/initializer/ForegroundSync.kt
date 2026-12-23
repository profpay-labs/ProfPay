package com.profpay.wallet.initializer

import android.util.Log
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import com.profpay.domain.market.repository.MarketQuotesSync
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.core.security.backup.ActiveWalletBackupSync
import com.profpay.core.security.lock.WalletSession
import com.profpay.wallet.workers.AutomaticAmlScheduler
import dagger.Lazy
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ForegroundSync @Inject constructor(
    private val network: NetworkMonitor,
    private val lock: AppLockManager,
    private val wallets: ActiveWalletManager,
    private val history: WalletHistorySync,
    private val backups: Lazy<ActiveWalletBackupSync>,
    private val initializer: AppInitializer,
    private val market: MarketQuotesSync,
    private val automaticAml: AutomaticAmlScheduler,
    private val amlSettings: AutoAmlSettingsRepository,
    private val privacy: WalletPrivacy,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun observe(space: WalletSpace): Unit = coroutineScope {
        launch { refreshWhenOnline() }
        syncUnlockedWallet(space)
    }

    private suspend fun refreshWhenOnline() {
        network.isConnected.collectLatest { online ->
            if (!online) return@collectLatest

            coroutineScope {
                launch { runTask("Регистрация устройства") { initializer.registerDevice() } }
                runTask("Котировки") { market.refresh() }
            }
        }
    }

    private suspend fun syncUnlockedWallet(space: WalletSpace) {
        combine(
            wallets.activeWalletSelection,
            lock.unlockedSession,
            network.state,
        ) { wallet, unlock, connection ->
            if (connection.internet && unlock != null && wallet.walletId > 0) WalletSession(wallet, unlock) else null
        }.distinctUntilChanged().collectLatest { session ->
            if (session == null || !isCurrent(session)) return@collectLatest

            // collectLatest дожидается завершения обеих подписок перед запуском следующей сессии.
            coroutineScope {
                if (space == WalletSpace.Primary) {
                    launch {
                        observeWithRetry(session, "Автокопии Drive") { backups.get().observe(session) }
                    }
                    launch {
                        if (isCurrent(session)) runTask("Автопроверка AML") { automaticAml.request() }
                    }
                }

                withContext(ioDispatcher) {
                    observeWithRetry(session, "История кошелька") {
                        history.observe(
                            session.wallet.walletId,
                            autoAmlSince = {
                                if (space == WalletSpace.Primary && isCurrent(session) && !privacy.isPrivate()) {
                                    amlSettings.enabledSince()
                                } else {
                                    null
                                }
                            },
                            onAutomaticAmlQueued = automaticAml::request,
                        )
                    }
                }
            }
        }
    }

    private fun isCurrent(session: WalletSession): Boolean =
        wallets.activeWalletSelection.value === session.wallet &&
            lock.unlockedSession.value === session.unlock &&
            network.state.value.internet

    private suspend fun observeWithRetry(session: WalletSession, task: String, observe: suspend () -> Unit) {
        while (isCurrent(session)) {
            if (runTask(task, observe)) return

            delay(30.seconds)
        }
    }

    private suspend fun runTask(task: String, action: suspend () -> Unit): Boolean {
        return try {
            action()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w("ForegroundSync", "$task: работа прервана (${failure.javaClass.simpleName})")
            false
        }
    }
}
