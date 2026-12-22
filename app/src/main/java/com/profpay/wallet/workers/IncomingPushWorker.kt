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
import com.profpay.wallet.notification.IncomingPushQueue
import dagger.Lazy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

@HiltWorker
class IncomingPushWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val queue: IncomingPushQueue,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (WalletSpace.current != WalletSpace.Primary) return Result.success()

        return try {
            if (queue.drain()) Result.retry() else Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("IncomingPush", "Очередь временно недоступна (${error.javaClass.simpleName})")
            Result.retry()
        }
    }
}

class IncomingPushScheduler @Inject constructor(private val work: Lazy<WorkManager>) {
    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun request() {
        val job = OneTimeWorkRequestBuilder<IncomingPushWorker>().setConstraints(connected).build()
        work.get().enqueueUniqueWork("wallet_incoming_push", ExistingWorkPolicy.KEEP, job)
    }

    fun scheduleRecovery() {
        // Room и WorkManager фиксируют задания отдельно. Этот проход подберёт запись после обрыва между ними.
        val job = PeriodicWorkRequestBuilder<IncomingPushWorker>(15, TimeUnit.MINUTES)
            .setConstraints(connected)
            .build()

        work.get().enqueueUniquePeriodicWork("wallet_incoming_push_recovery", ExistingPeriodicWorkPolicy.KEEP, job)
        request()
    }
}
