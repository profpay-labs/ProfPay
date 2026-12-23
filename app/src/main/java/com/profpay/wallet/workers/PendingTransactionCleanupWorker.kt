package com.profpay.wallet.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.profpay.domain.transfer.usecase.CleanupExpiredTransactions
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

@HiltWorker
class PendingTransactionCleanupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val cleanup: CleanupExpiredTransactions,
) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result =
        runWorkerPass("PendingTransactionCleanup", "Очистка отложена") {
            cleanup()
            false
        }

    companion object {
        private const val WORK_NAME = "pending_transaction_cleanup"

        fun schedule(context: Context) {
            val workRequest = PeriodicWorkRequestBuilder<PendingTransactionCleanupWorker>(
                15, TimeUnit.MINUTES, // Минимальный интервал
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest,
            )
        }
    }
}
