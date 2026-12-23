package com.profpay.wallet.workers

import android.content.Context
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
import com.profpay.domain.transfer.usecase.RefreshQueuedBalances
import dagger.Lazy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltWorker
class BalanceRefreshWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val refreshBalances: RefreshQueuedBalances,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        runWorkerPass("BalanceRefresh", "Обновление балансов отложено") {
            refreshBalances()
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
