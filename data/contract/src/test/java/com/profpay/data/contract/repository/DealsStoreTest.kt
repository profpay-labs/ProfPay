package com.profpay.data.contract.repository

import android.util.Log
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.result.UserDealsResult
import com.profpay.domain.contract.repository.ContractRepository
import com.profpay.domain.contract.repository.DealsRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DealsStoreTest {
    @Test
    fun keepsLastSuccessfulListOnFailureAndPublishesTheNextResponse() = runBlocking {
        val profile = mockk<ProfileLocalRepository>()
        val remote = mockk<ContractRepository>()
        val firstDeal = mockk<Deal>()
        val nextDeal = mockk<Deal>()
        val failure = IOException("Temporarily unavailable")
        coEvery { profile.getUserId() } returns 7L
        coEvery { remote.getUserDeals(7L) } returnsMany listOf(
            Result.success(UserDealsResult(listOf(firstDeal), 1)),
            Result.failure(failure),
            Result.success(UserDealsResult(listOf(nextDeal), 2)),
            Result.success(UserDealsResult(emptyList(), 3)),
        )

        val repository: DealsRepository = DealsStore(remote, profile)
        assertTrue(repository.deals.first().isEmpty())

        repository.refresh().getOrThrow()
        assertEquals(listOf(firstDeal), repository.deals.first())

        mockkStatic(Log::class)
        try {
            every { Log.e("DealsStore", "Temporarily unavailable") } returns 0

            assertSame(failure, repository.refresh().exceptionOrNull())
            assertEquals(listOf(firstDeal), repository.deals.first())
        } finally {
            unmockkStatic(Log::class)
        }

        repository.refresh().getOrThrow()
        assertEquals(listOf(nextDeal), repository.deals.first())

        repository.refresh().getOrThrow()
        assertTrue(repository.deals.first().isEmpty())
        coVerify(exactly = 4) { remote.getUserDeals(7L) }
    }
}
