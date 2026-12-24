package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.transfer.usecase.RefreshQueuedBalances
import java.math.BigInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class BalanceRefreshSync internal constructor(
    private val db: AppDatabase,
    private val addresses: TronAddressApi,
    private val nowMillis: () -> Long,
    private val io: CoroutineDispatcher,
) : RefreshQueuedBalances.Queue {
    @Inject
    constructor(
        db: AppDatabase,
        addresses: TronAddressApi,
        @IoDispatcher io: CoroutineDispatcher,
    ) : this(db, addresses, System::currentTimeMillis, io)

    private val sync get() = db.getWalletSyncDao()
    private val refreshes = Mutex()

    /** Отложенные задачи подберёт следующий периодический или ручной проход. */
    override suspend fun drain(): Boolean {
        val batch = sync.pendingForBackground(nowMillis(), BATCH_SIZE)
        for (target in batch) {
            refresh(target)
        }

        return sync.pendingForBackground(nowMillis(), 1).isNotEmpty()
    }

    internal suspend fun refresh(target: BalanceRefresh, isCurrent: suspend () -> Boolean = { true }): Boolean =
        refreshes.withLock {
            // Другой проход мог завершить, заменить или отложить задачу после чтения очереди.
            if (!isCurrent() || !sync.isReady(target.id, nowMillis())) return@withLock true

            val balance = try {
                readBalance(target)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (unavailable: TronUnavailableException) {
                throw unavailable
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                if (isCurrent()) {
                    sync.deferBalanceRequest(
                        target.owner, target.address, target.token, nowMillis() + RETRY_DELAY,
                    )
                }
                Log.w("BalanceRefresh", "Баланс адреса не обновлён (${error.javaClass.simpleName})")

                return@withLock false
            }

            if (isCurrent()) sync.complete(target, balance)

            true
        }

    private suspend fun readBalance(target: BalanceRefresh): BigInteger {
        val value = runInterruptible(io) {
            when (target.token) {
                "TRX" -> addresses.getTrxBalance(target.address)
                "USDT" -> addresses.getUsdtBalance(target.address)
                else -> error("Unsupported balance asset")
            }
        }
        check(value.signum() >= 0)

        return value
    }

    private companion object {
        const val BATCH_SIZE = 24
        val RETRY_DELAY = 1.minutes.inWholeMilliseconds
    }
}
