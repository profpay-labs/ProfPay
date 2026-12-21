package com.profpay.wallet.presentation.viewmodel.wallet

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class WalletSystemTRXScreenViewModelTest {
    private val lock = AppLockManager(mockk<PinManager> { coEvery { hasPin() } returns true })
    private val savedState = SavedStateHandle()
    private var activeWalletId = 1L
    private val active = mockk<ActiveWalletManager> {
        every { activeWalletId } answers { this@WalletSystemTRXScreenViewModelTest.activeWalletId }
    }
    private val repository = mockk<CentralAddressLocalRepository>(relaxUnitFun = true) {
        every { observeSummary() } returns flowOf(null)
    }
    private val uri = mockk<Uri>()
    private val files = mockk<ContentResolver>()
    private val models = mutableListOf<WalletSystemTRXScreenViewModel>()

    @BeforeEach
    fun mockClock() {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } returns 100L
        lock.unlock()
    }

    @AfterEach
    fun cleanup() {
        models.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
        unmockkStatic(SystemClock::class)
    }

    @Test
    fun switchingWalletWhileThePickerIsOpenStopsBothFileOperations() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)

        for (kind in ReserveDocument.entries) {
            activeWalletId = 1
            lock.unlock()
            assertTrue(viewModel(dispatcher).launchDocumentPicker(kind) {})
            lock.onBackground()
            activeWalletId = 2

            val returned = viewModel(dispatcher)
            val pickedWallet = returned.documentReturned(kind)
            assertEquals(1L, pickedWallet)

            val result = runCatching {
                when (kind) {
                    ReserveDocument.Save -> returned.saveBackup(files, uri, pickedWallet)
                    ReserveDocument.Restore -> returned.restoreBackup(files, uri, pickedWallet)
                }
            }

            assertInstanceOf(ReserveBackupWalletChanged::class.java, result.exceptionOrNull())
        }

        verify(exactly = 0) { files.openInputStream(any()) }
        verify(exactly = 0) { files.openOutputStream(any(), any()) }
        coVerify(exactly = 0) { repository.exportBackup(any()) }
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    @Test
    fun changingWalletWhileWaitingForPinStopsTheRestoreBeforeReadingTheFile() = runTest {
        val model = viewModel(StandardTestDispatcher(testScheduler))
        assertTrue(model.launchDocumentPicker(ReserveDocument.Restore) {})
        lock.onBackground()
        val pickedWallet = model.documentReturned(ReserveDocument.Restore)

        val attempt = async { runCatching { model.restoreBackup(files, uri, pickedWallet) } }
        runCurrent()
        assertFalse(attempt.isCompleted)

        activeWalletId = 2
        lock.unlock()
        assertInstanceOf(ReserveBackupWalletChanged::class.java, attempt.await().exceptionOrNull())
        verify(exactly = 0) { files.openInputStream(any()) }
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    @Test
    fun changingWalletDuringFileReadStopsTheRestoreBeforeWritingTheReserve() = runTest {
        val model = viewModel(StandardTestDispatcher(testScheduler))
        assertTrue(model.launchDocumentPicker(ReserveDocument.Restore) {})
        val pickedWallet = model.documentReturned(ReserveDocument.Restore)
        every { files.openInputStream(uri) } answers {
            activeWalletId = 2
            byteArrayOf(1).inputStream()
        }

        val result = runCatching { model.restoreBackup(files, uri, pickedWallet) }

        assertInstanceOf(ReserveBackupWalletChanged::class.java, result.exceptionOrNull())
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    @Test
    fun savingVerifiesTheFileForThePickedWalletWithoutRestoringTheReserve() = runTest {
        val model = viewModel(StandardTestDispatcher(testScheduler))
        assertTrue(model.launchDocumentPicker(ReserveDocument.Save) {})
        val pickedWallet = model.documentReturned(ReserveDocument.Save)
        val output = ByteArrayOutputStream()
        val backup = byteArrayOf(1, 2, 3)
        every { files.openOutputStream(uri, "wt") } returns output
        every { files.openInputStream(uri) } answers { output.toByteArray().inputStream() }
        coEvery { repository.exportBackup(1) } returns backup

        model.saveBackup(files, uri, pickedWallet)

        assertArrayEquals(backup, output.toByteArray())
        coVerify(exactly = 1) { repository.verifyBackup(1, match { it.contentEquals(backup) }) }
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    private fun viewModel(dispatcher: TestDispatcher): WalletSystemTRXScreenViewModel {
        Dispatchers.setMain(dispatcher)

        return WalletSystemTRXScreenViewModel(repository, active, lock, savedState, dispatcher).also(models::add)
    }
}
