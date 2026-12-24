package com.profpay.domain.backup

import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.InstallationEnrollment
import com.profpay.domain.user.repository.ProfileMergeJournal
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.UserAgreement
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.WalletDataResult
import com.profpay.domain.wallet.repository.WalletRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoreWalletBackupTest {
    @Test
    fun reloadsTheIndicesForAnOlderCopyAndNeverCommitsAfterTheSessionEnds() = runBlocking {
        val archive = mockk<BackupImportSession>()
        val remote = mockk<ProfileRestoreRepository>()
        val wallets = mockk<WalletRepository>()
        val journal = mockk<ProfileMergeJournal>()
        val wallet = WalletAddressesData(
            ByteArray(0),
            listOf(
                WalletAddressesData.AddressData("fixture-root", "root-public", 0, 0),
                WalletAddressesData.AddressData("fixture-cell", "cell-public", 1, 8),
            ),
        )
        var active = true
        every { archive.id } returns "fixture-copy"
        every { archive.owner } returns 17L
        every { archive.walletAddresses } returns listOf("fixture-root")
        coEvery { archive.requireAccess() } coAnswers {
            if (!active) throw CancellationException("Test session ended")
        }
        coEvery { archive.prepare("fixture-root", listOf(8)) } returns wallet
        coEvery { archive.validate(null) } returns Unit
        coEvery { wallets.getWalletData("fixture-root") } returns Result.success(WalletDataResult(17, listOf(0, 8), ""))
        every { journal.attach(any()) } answers { firstArg() }
        coEvery { remote.restore(any(), any()) } coAnswers {
            val profile = firstArg<com.profpay.domain.user.repository.LocalProfileForRestore>()
            assertEquals(8, profile.wallets.single().sots.single().derivationIndex)
            active = false
            UserProfile(17, "fixture-installation", deviceToken = null, isActive = true, mergeAttemptId = "fixture-merge")
        }
        val restore = RestoreWalletBackup(
            state = mockk<AppStateRepository> { coEvery { getAppState() } returns AppState.NotRegistered },
            installation = mockk<InstallationEnrollment> {
                coEvery { installationId() } returns "fixture-installation"
                coEvery { deviceToken() } returns "fixture-device"
                every { installationSecret() } returns "fixture-secret"
            },
            agreement = mockk<UserAgreement> { every { isAccepted() } returns true },
            addresses = mockk(),
            ownership = mockk(),
            remote = remote,
            wallets = wallets,
            mergeAttempts = journal,
        )

        val error = runCatching {
            restore.restore(archive, setOf("fixture-root"), includeReserve = false, consent = null)
        }.exceptionOrNull()

        assertTrue(error is CancellationException)
        coVerify(exactly = 1) { archive.prepare("fixture-root", listOf(8)) }
        coVerify(exactly = 0) { archive.commit(any(), any()) }
        coVerify(exactly = 0) { journal.complete(any()) }
    }
}
