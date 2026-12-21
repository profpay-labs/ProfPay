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
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

@HiltWorker
class AutomaticAmlWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val queue: AutomaticAmlQueue,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (WalletSpace.current != WalletSpace.Primary) return Result.success()

        return try {
            if (queue.drain()) Result.retry() else Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("AutomaticAml", "Очередь временно недоступна (${failure.javaClass.simpleName})")
            Result.retry()
        }
    }
}

class AutomaticAmlScheduler @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun request() {
        val job = OneTimeWorkRequestBuilder<AutomaticAmlWorker>().setConstraints(connected).build()
        WorkManager.getInstance(context).enqueueUniqueWork("automatic_aml", ExistingWorkPolicy.KEEP, job)
    }

    fun scheduleRecovery() {
        // Если процесс завершился между записью в Room и запуском worker, периодический проход найдёт задание.
        val job = PeriodicWorkRequestBuilder<AutomaticAmlWorker>(15, TimeUnit.MINUTES).setConstraints(connected).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("automatic_aml_recovery", ExistingPeriodicWorkPolicy.KEEP, job)
    }
}
