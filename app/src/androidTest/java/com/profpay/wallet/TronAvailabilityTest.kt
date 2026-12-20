package com.profpay.wallet

import com.profpay.core.tron.network.TronNodeManager
import com.profpay.core.tron.network.TronUnavailableException
import io.grpc.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch

class TronAvailabilityTest {
    @Test
    fun exhaustedNodesReturnNetworkFailureWithoutSynthesizingZeroBalance() {
        val timeout = SocketTimeoutException()
        val failure = runCatching {
            TronNodeManager.executeWithFailover { throw timeout }
        }.exceptionOrNull()
        assertSame(timeout, (failure as TronUnavailableException).cause)
    }

    @Test
    fun cancellationIsNeverConvertedIntoAConnectionError() = runBlocking {
        val cancelled = CancellationException()
        val failure = runCatching {
            TronNodeManager.executeWithFailoverSuspend { throw cancelled }
        }.exceptionOrNull()
        assertSame(cancelled, failure)
    }

    @Test
    fun leavingAddressScreenCancelsAnInterruptedGrpcRead() = runBlocking {
        supervisorScope {
            val started = CompletableDeferred<Unit>()
            val keepBlocked = CountDownLatch(1)
            val read = async {
                TronNodeManager.executeWithFailoverSuspend {
                    runInterruptible {
                        started.complete(Unit)
                        try {
                            keepBlocked.await()
                        } catch (error: InterruptedException) {
                            throw Status.CANCELLED.withDescription("Thread interrupted")
                                .withCause(error)
                                .asRuntimeException()
                        }
                    }
                }
            }

            withTimeout(3_000) { started.await() }
            read.cancel()
            val failure = withTimeout(3_000) { runCatching { read.await() }.exceptionOrNull() }

            assertTrue("Expected coroutine cancellation, received $failure", failure is CancellationException)
        }
    }

    @Test
    fun grpcCancellingAnActiveReadReportsTronAsUnavailable() = runBlocking {
        val cancelled = Status.CANCELLED.asRuntimeException()
        val failure = runCatching {
            TronNodeManager.executeWithFailoverSuspend { throw cancelled }
        }.exceptionOrNull()

        assertTrue("Expected network unavailability, received $failure", failure is TronUnavailableException)
        assertSame(cancelled, failure?.cause)
    }
}
