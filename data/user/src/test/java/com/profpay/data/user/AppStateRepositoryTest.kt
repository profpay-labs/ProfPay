package com.profpay.data.user

import com.profpay.core.database.dao.ProfileDao
import com.profpay.core.database.dao.wallet.WalletProfileDao
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.data.user.repository.AppStateRepositoryImpl
import com.profpay.domain.user.model.AppState
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AppStateRepositoryTest {
    @Test
    fun onlyAnEmptyInstallationNeedsOnboardingWhenProfileIsMissing() = runTest {
        val profiles = mockk<ProfileDao>()
        val wallets = mockk<WalletProfileDao>()
        val repository = AppStateRepositoryImpl(profiles, wallets)
        coEvery { profiles.getProfile() } returns null
        coEvery { wallets.getWalletsCount() } returns 0

        assertEquals(AppState.NotRegistered, repository.getAppState())

        coEvery { wallets.getWalletsCount() } returns 2
        assertEquals(AppState.NeedsProfileRestore, repository.getAppState())

        coEvery { profiles.getProfile() } returns ProfileEntity(userId = 3)
        assertEquals(AppState.NeedsProfileRestore, repository.getAppState())

        coEvery { profiles.getProfile() } returns ProfileEntity(userId = 3, appId = "app")
        assertEquals(AppState.Registered(3, "app", 2), repository.getAppState())
    }
}
