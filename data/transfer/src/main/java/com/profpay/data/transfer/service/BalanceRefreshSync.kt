package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class BalanceRefreshSync @Inject constructor(
    private val db: AppDatabase,
    private val addresses: TronAddressApi,
) {
    private val sync get() = db.getWalletSyncDao()
    private val refreshes = Mutex()

    /** Возвращает true, пока для следующего прохода остались задания. */
    suspend fun drain(): Boolean {
        val batch = sync.pendingForBackground(BATCH_SIZE)

        for (target in batch) {
            try {
                refresh(target)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unavailable: TronUnavailableException) {
                // При общем сбое RPC оставляем остаток очереди до следующего прохода.
                throw unavailable
            } catch (error: Exception) {
                Log.w("BalanceRefresh", "Баланс адреса не обновлён (${error.javaClass.simpleName})")
            }
        }

        return sync.pendingForBackground(1).isNotEmpty()
    }

    internal suspend fun refresh(target: BalanceRefresh, isCurrent: suspend () -> Boolean = { true }) {
        refreshes.withLock {
            // Фоновый worker и синхронизация открытого кошелька читают одну очередь.
            if (!isCurrent() || !sync.isPending(target.id)) return

            val balance = runInterruptible {
                when (target.token) {
                    "TRX" -> addresses.getTrxBalance(target.address)
                    "USDT" -> addresses.getUsdtBalance(target.address)
                    else -> error("Unsupported balance asset")
                }
            }

            if (isCurrent()) sync.complete(target, balance)
        }
    }

    private companion object {
        const val BATCH_SIZE = 24
    }
}
