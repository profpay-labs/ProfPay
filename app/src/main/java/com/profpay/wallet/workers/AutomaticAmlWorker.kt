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
import com.profpay.domain.aml.usecase.ProcessAutomaticAml
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltWorker
class AutomaticAmlWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val processAml: ProcessAutomaticAml,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        runWorkerPass("AutomaticAml", "Очередь временно недоступна") {
            processAml()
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
