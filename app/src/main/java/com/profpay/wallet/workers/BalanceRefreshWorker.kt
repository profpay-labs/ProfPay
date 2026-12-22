package com.profpay.wallet.workers

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.data.transfer.service.BalanceRefreshSync
import dagger.Lazy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

@HiltWorker
class BalanceRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val balances: BalanceRefreshSync,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (WalletSpace.current != WalletSpace.Primary) return Result.success()

        return try {
            if (withContext(io) { balances.drain() }) Result.retry() else Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("BalanceRefresh", "Обновление балансов отложено (${error.javaClass.simpleName})")
            Result.retry()
        }
    }
}

class BalanceRefreshScheduler @Inject constructor(private val work: Lazy<WorkManager>) {
    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun request() {
        val job = OneTimeWorkRequestBuilder<BalanceRefreshWorker>().setConstraints(connected).build()
        work.get().enqueueUniqueWork("wallet_balance_refresh", ExistingWorkPolicy.KEEP, job)
    }

    fun scheduleRecovery() {
        // Room и WorkManager фиксируют данные отдельно. Периодический проход подберёт оставшуюся задачу.
        val job = PeriodicWorkRequestBuilder<BalanceRefreshWorker>(15, TimeUnit.MINUTES)
            .setConstraints(connected)
            .build()

        work.get().enqueueUniquePeriodicWork("wallet_balance_recovery", ExistingPeriodicWorkPolicy.KEEP, job)
    }
}
