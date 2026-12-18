package com.profpay.wallet

import com.profpay.core.tron.network.TronNodeManager
import com.profpay.core.tron.network.TronUnavailableException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertSame
import org.junit.Test
import java.net.SocketTimeoutException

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
}
