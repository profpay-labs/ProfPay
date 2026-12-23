package com.profpay.wallet.workers

import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker.Result
import androidx.work.ProgressUpdater
import androidx.work.WorkerParameters
import androidx.work.impl.utils.taskexecutor.TaskExecutor
import com.profpay.domain.aml.usecase.ProcessAutomaticAml
import com.profpay.domain.security.repository.WalletBackgroundAccess
import com.profpay.domain.transfer.usecase.ProcessIncomingPushes
import com.profpay.domain.transfer.usecase.RefreshQueuedBalances
import com.profpay.wallet.App
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.mockito.Mockito

class WorkerCompatibilityTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val workerFactory = (context.applicationContext as App).workManagerConfiguration.workerFactory

    @Test
    fun hiltFactoryResolvesTheWorkerNamesPersistedBeforeTheRefactoring() {
        val persistedNames = listOf(
            "com.profpay.wallet.workers.AutomaticAmlWorker",
            "com.profpay.wallet.workers.IncomingPushWorker",
            "com.profpay.wallet.workers.BalanceRefreshWorker",
            "com.profpay.wallet.workers.PendingTransactionCleanupWorker",
        )

        for (name in persistedNames) {
            val parameters = parameters(runAttemptCount = 2)
            val worker = workerFactory.createWorker(context, name, parameters)

            assertNotNull(name, worker)
            assertEquals(name, worker?.javaClass?.name)
            assertEquals(parameters.id, worker?.id)
            assertEquals(2, worker?.runAttemptCount)
        }
    }

    @Test
    fun queueWorkersRetryAfterFailureAndFinishOnceTheQueueDrains() = runBlocking {
        for (createWorker in queueWorkers(WalletBackgroundAccess { true })) {
            var passes = 0
            val drain: suspend () -> Boolean = {
                when (passes++) {
                    0 -> throw IOException("test interruption")
                    1 -> true
                    else -> false
                }
            }

            assertEquals(Result.retry(), createWorker(parameters(0), drain).doWork())
            assertEquals(Result.retry(), createWorker(parameters(1), drain).doWork())
            assertEquals(Result.success(), createWorker(parameters(2), drain).doWork())
            assertEquals(3, passes)
        }
    }

    @Test
    fun hiddenWalletCompletesWithoutOpeningTheQueues() = runBlocking {
        for (createWorker in queueWorkers(WalletBackgroundAccess { false })) {
            val worker = createWorker(parameters(1)) { error("The hidden wallet must not drain a sync queue") }

            assertEquals(Result.success(), worker.doWork())
        }
    }

    @Test
    fun workerCancellationIsPropagated() = runBlocking {
        for (createWorker in queueWorkers(WalletBackgroundAccess { true })) {
            val cancellation = CancellationException("test cancellation")
            val worker = createWorker(parameters(0)) { throw cancellation }

            val failure = runCatching { worker.doWork() }.exceptionOrNull()
            assertSame(cancellation, failure)
        }
    }

    private fun queueWorkers(
        access: WalletBackgroundAccess,
    ): List<(WorkerParameters, suspend () -> Boolean) -> CoroutineWorker> = listOf(
        { parameters, drain ->
            val operation = ProcessAutomaticAml(access, ProcessAutomaticAml.Queue(drain))
            AutomaticAmlWorker(context, parameters, operation)
        },
        { parameters, drain ->
            val operation = ProcessIncomingPushes(access, ProcessIncomingPushes.Queue(drain))
            IncomingPushWorker(context, parameters, operation)
        },
        { parameters, drain ->
            val operation = RefreshQueuedBalances(access, RefreshQueuedBalances.Queue(drain))
            BalanceRefreshWorker(context, parameters, operation)
        },
    )

    private fun parameters(runAttemptCount: Int) = WorkerParameters(
        UUID.randomUUID(),
        Data.EMPTY,
        emptyList(),
        WorkerParameters.RuntimeExtras(),
        runAttemptCount,
        0,
        Executor { it.run() },
        Dispatchers.Default,
        Mockito.mock(TaskExecutor::class.java),
        workerFactory,
        Mockito.mock(ProgressUpdater::class.java),
        Mockito.mock(ForegroundUpdater::class.java),
    )
}
