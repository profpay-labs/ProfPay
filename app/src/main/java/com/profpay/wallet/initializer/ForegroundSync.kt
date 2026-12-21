package com.profpay.wallet.initializer

import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.backup.WalletBackups
import com.profpay.wallet.workers.AutomaticAmlScheduler
import dagger.Lazy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class ForegroundSync @Inject constructor(
    private val network: NetworkMonitor,
    private val lock: AppLockManager,
    private val wallets: ActiveWalletManager,
    private val history: WalletHistorySync,
    private val backups: Lazy<WalletBackups>,
    private val initializer: AppInitializer,
    private val market: MarketSync,
    private val automaticAml: AutomaticAmlScheduler,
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
                launch { initializer.registerDevice() }
                market.refresh()
            }
        }
    }

    private suspend fun syncUnlockedWallet(space: WalletSpace) {
        combine(
            wallets.activeWalletIdFlow,
            lock.isLocked,
            network.isConnected,
        ) { id, locked, online ->
            id.takeIf { online && !locked && it > 0 }
        }.distinctUntilChanged().collectLatest { walletId ->
            if (walletId == null) return@collectLatest

            if (space == WalletSpace.Primary) automaticAml.request()

            coroutineScope {
                if (space == WalletSpace.Primary) {
                    launch { backups.get().observe() }
                }

                withContext(ioDispatcher) { history.observe(walletId) }
            }
        }
    }
}
