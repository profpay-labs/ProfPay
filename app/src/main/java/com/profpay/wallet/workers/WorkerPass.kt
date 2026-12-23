package com.profpay.wallet.workers

import android.util.Log
import androidx.work.ListenableWorker.Result
import kotlinx.coroutines.CancellationException

internal suspend fun runWorkerPass(
    tag: String,
    retryMessage: String,
    needsRetry: suspend () -> Boolean,
): Result = try {
    if (needsRetry()) Result.retry() else Result.success()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Log.w(tag, "$retryMessage (${failure.javaClass.simpleName})")
    Result.retry()
}
