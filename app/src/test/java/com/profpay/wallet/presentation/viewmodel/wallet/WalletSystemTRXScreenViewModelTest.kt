package com.profpay.wallet.presentation.viewmodel.wallet

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.DocumentAccessExpired
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.data.wallet.backup.SystemTrxBackupStorage
import com.profpay.data.wallet.operation.SystemTrxOperation
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.feature.wallet.presentation.systemtrx.WalletSystemTRXScreenViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletSystemTRXScreenViewModelTest {
    private val lock = AppLockManager(mockk<PinManager> { coEvery { hasPin() } returns true })
    private val selection = MutableStateFlow(ActiveWalletManager.Selection(1L))
    private val active = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns selection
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
        val model = viewModel(StandardTestDispatcher(testScheduler))
        val request = checkNotNull(model.beginDocument())

        lock.onBackground()
        selection.value = ActiveWalletManager.Selection(2L)

        assertFalse(model.documentReturned(request))
        lock.onForeground(elapsedMillis = 101L, deviceUnlocked = true)
        lock.unlock()

        val save = runCatching {
            model.saveBackup(request, uri)
        }
        val restore = runCatching { model.restoreBackup(request, uri) }

        assertInstanceOf(DocumentAccessExpired::class.java, save.exceptionOrNull())
        assertInstanceOf(DocumentAccessExpired::class.java, restore.exceptionOrNull())
        verify(exactly = 0) { files.openInputStream(any()) }
        verify(exactly = 0) { files.openOutputStream(any(), any()) }
        coVerify(exactly = 0) { repository.exportBackup(any()) }
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    @Test
    fun lockingWhileWaitingForPickerResumePreventsReadingAfterPinUnlock() = runTest {
        val model = viewModel(StandardTestDispatcher(testScheduler))
        val request = checkNotNull(model.beginDocument())
        lock.onBackground()
        assertTrue(model.documentReturned(request))

        val attempt = async { runCatching { model.restoreBackup(request, uri) } }
        runCurrent()
        assertFalse(attempt.isCompleted)

        lock.lock()
        lock.unlock()

        assertInstanceOf(DocumentAccessExpired::class.java, attempt.await().exceptionOrNull())
        verify(exactly = 0) { files.openInputStream(any()) }
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    @Test
    fun changingWalletDuringFileReadStopsTheRestoreBeforeWritingTheReserve() = runTest {
        val model = viewModel(StandardTestDispatcher(testScheduler))
        val request = checkNotNull(model.beginDocument())
        assertTrue(model.documentReturned(request))
        every { files.openInputStream(uri) } answers {
            selection.value = ActiveWalletManager.Selection(2L)
            byteArrayOf(1).inputStream()
        }

        val result = runCatching { model.restoreBackup(request, uri) }

        assertInstanceOf(DocumentAccessExpired::class.java, result.exceptionOrNull())
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    @Test
    fun savingVerifiesTheFileForThePickedWalletWithoutRestoringTheReserve() = runTest {
        val model = viewModel(StandardTestDispatcher(testScheduler))
        val request = checkNotNull(model.beginDocument())
        lock.onBackground()
        assertTrue(model.documentReturned(request))
        lock.onForeground(elapsedMillis = 101L, deviceUnlocked = true)

        val output = ByteArrayOutputStream()
        val backup = byteArrayOf(1, 2, 3)
        every { files.openOutputStream(uri, "wt") } returns output
        every { files.openInputStream(uri) } answers { output.toByteArray().inputStream() }
        coEvery { repository.exportBackup(1) } returns backup

        model.saveBackup(request, uri)

        assertArrayEquals(backup, output.toByteArray())
        coVerify(exactly = 1) { repository.verifyBackup(1, match { it.contentEquals(backup) }) }
        coVerify(exactly = 0) { repository.restoreBackup(any(), any()) }
    }

    private fun viewModel(dispatcher: TestDispatcher): WalletSystemTRXScreenViewModel {
        Dispatchers.setMain(dispatcher)

        val operations = SystemTrxOperation(repository, lock, WalletDocumentAccess(active, lock), dispatcher)

        val context = mockk<Context> { every { contentResolver } returns files }
        val documents = SystemTrxBackupStorage(operations, context)

        return WalletSystemTRXScreenViewModel(operations, documents)
            .also(models::add)
    }
}
