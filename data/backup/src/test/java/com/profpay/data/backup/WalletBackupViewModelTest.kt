package com.profpay.data.backup

import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.viewModelScope
import com.profpay.core.crypto.WalletFile
import com.profpay.core.security.backup.WalletBackupOperations
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.lock.WalletSession
import com.profpay.data.backup.document.BackupDocuments
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.exception.BackupImportInterrupted
import com.profpay.domain.wallet.model.BackupInventory
import com.profpay.domain.wallet.model.BackupItem
import com.profpay.domain.wallet.model.BackupSaveStatus
import com.profpay.feature.settings.presentation.backups.PickBackup
import com.profpay.feature.settings.presentation.backups.WalletBackupViewModel
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletBackupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val lock = AppLockManager(mockk())
    private val selection = MutableStateFlow(ActiveWalletManager.Selection(1L))
    private val wallets = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns selection
    }

    private val documents = mockk<BackupDocuments>()
    private val store = mockk<WalletBackupStore>(relaxUnitFun = true)
    private val backups = mockk<WalletBackups>()
    private val importer = mockk<ImportWalletBackup>()
    private val uri = mockk<Uri>()
    private val address = "T" + "A".repeat(33)
    private val password = UUID.randomUUID().toString().toCharArray()
    private lateinit var operations: WalletBackupOperations
    private lateinit var model: WalletBackupViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } returns 100L
        every { store.isCurrent(any()) } answers { isCurrent(firstArg()) }
        coEvery { store.requireAccess(any()) } coAnswers {
            if (!isCurrent(firstArg())) throw BackupImportInterrupted()
        }

        lock.unlock()
        val restoration = WalletBackupRestore(documents, store, importer, wallets, lock, dispatcher)
        operations = WalletBackupOperationsImpl(store, backups, documents, restoration, dispatcher)
        model = WalletBackupViewModel(operations, WalletDocumentAccess(wallets, lock))
        model.start(restore = true)
    }

    @AfterEach
    fun tearDown() {
        model.leaveScreen()
        model.viewModelScope.cancel()
        password.fill('\u0000')
        unmockkStatic(SystemClock::class)
        Dispatchers.resetMain()
    }

    @Test
    fun historyShowsExistingCopiesAndThePendingSaveSeparately() = runTest(dispatcher) {
        val history = BackupHistory(listOf(BackupInfo("previous", "FILE", 1, false, 1, false)), emptyList())
        coEvery { backups.history() } returns history
        coEvery { backups.saveStatus() } returns BackupSaveStatus(autoEnabled = false, paused = false, pending = true)

        model.show(BackupPage.History)

        val state = model.state.first { !it.busy }
        assertEquals(BackupPage.History, state.page)
        assertEquals(history, state.history)
        assertTrue(state.pendingSave)
        assertNull(state.error)
        coVerify(exactly = 1) { backups.history() }
        coVerify(exactly = 0) { backups.resumePendingSave(any()) }
    }

    @Test
    fun automaticExportSavesThePreparedCopyAfterAllThreeDriveDestinationsAreSelected() = runTest(dispatcher) {
        val targets = List(3) { mockk<Uri>() }
        val registration = BackupRegistrationRecord("REGISTER", "12345678-fixture", "test-key", listOf(address))
        val file = SealedBackup(byteArrayOf(), registration, owner = 1L, revision = "test", protectedKey = "wrapped")
        val history = BackupHistory(listOf(BackupInfo(file.id, "DRIVE_AUTO", 1, false, 1, false)), emptyList())
        val inventory = BackupInventory(listOf(BackupItem(address, "Test wallet", 7)), reserve = null)
        coEvery { store.inventory() } returns inventory
        coEvery { backups.prepare(setOf(address), null, password, true) } returns file
        targets.forEach { every { documents.isDrive(it) } returns true }
        coEvery { backups.save(file, targets, true) } returns history
        every { backups.enabled } returns true

        model.create(drive = true, automatic = true)
        model.state.first { it.page == BackupPage.Create && !it.busy }
        model.show(BackupPage.Password)
        model.password(password)

        targets.forEachIndexed { index, target ->
            val pick = model.picker.first()
            model.state.first { !it.busy }

            assertTrue(pick.create)
            assertEquals("ProfPay-12345678-${index + 1}.ppwallet", pick.name)
            coVerify(exactly = 0) { backups.save(any(), any(), any()) }

            val request = checkNotNull(model.documentLaunched(pick))
            model.documentReturned(pick, request, target)
        }

        val saved = model.state.first { it.page == BackupPage.Saved && !it.busy }
        assertEquals(history, saved.history)
        assertTrue(saved.autoEnabled)
        assertTrue(password.all { it == '\u0000' })
        coVerify(exactly = 1) { backups.save(file, targets, true) }
    }

    @Test
    fun switchingWalletDuringDriveProviderCheckDiscardsTheSave() = runTest(dispatcher) {
        val checking = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val delayedProviderCheck = object : WalletBackupOperations by operations {
            override suspend fun isDrive(uri: Uri): Boolean {
                checking.complete(Unit)

                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
        }
        model.viewModelScope.cancel()
        model = WalletBackupViewModel(delayedProviderCheck, WalletDocumentAccess(wallets, lock))
        model.start(restore = true)

        val registration = BackupRegistrationRecord("REGISTER", "12345678-fixture", "test-key", listOf(address))
        val file = SealedBackup(byteArrayOf(), registration, owner = 1L, revision = "test", protectedKey = "wrapped")
        val inventory = BackupInventory(listOf(BackupItem(address, "Test wallet", 7)), reserve = null)
        coEvery { store.inventory() } returns inventory
        coEvery { backups.prepare(setOf(address), null, password, true) } returns file

        model.create(drive = true, automatic = true)
        model.state.first { it.page == BackupPage.Create && !it.busy }
        model.show(BackupPage.Password)
        model.password(password)

        val pick = model.picker.first()
        model.state.first { !it.busy }
        val request = checkNotNull(model.documentLaunched(pick))
        model.documentReturned(pick, request, uri)
        checking.await()

        selection.value = ActiveWalletManager.Selection(2L)
        selection.value = ActiveWalletManager.Selection(1L)
        runCurrent()

        assertTrue(cancelled.isCompleted)
        assertFalse(model.state.value.busy)
        assertNotNull(model.state.value.error)
        coVerify(exactly = 0) { backups.save(any(), any(), any()) }
    }

    @Test
    fun switchingWalletAwayAndBackWhilePickerIsOpenDiscardsItsResult() = runTest(dispatcher) {
        val (pick, request) = launchPicker()
        lock.onBackground()
        selection.value = ActiveWalletManager.Selection(2L)
        selection.value = ActiveWalletManager.Selection(1L)

        model.documentReturned(pick, request, uri)
        lock.onForeground(101L, deviceUnlocked = true)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(BackupPage.Restore, model.state.value.page)
        assertNotNull(model.state.value.error)
        verify(exactly = 0) { documents.read(any()) }
        coVerify(exactly = 0) { importer.restore(any(), any(), any(), any(), any()) }
    }

    @Test
    fun returningFromPickerWaitsForUnlockAndSupportsTheFirstWallet() = runTest(dispatcher) {
        selection.value = ActiveWalletManager.Selection(ActiveWalletManager.NO_WALLET_ID)
        stubBackup()
        coEvery { importer.restore(any(), setOf(address), false, null, any()) } returns 7L

        val (pick, request) = launchPicker()
        lock.onBackground()
        model.documentReturned(pick, request, uri)
        runCurrent()
        verify(exactly = 0) { documents.read(any()) }

        lock.onForeground(101L, deviceUnlocked = true)
        runCurrent()
        assertEquals(BackupPage.Unlock, model.state.value.page)
        model.password(password)
        advanceUntilIdle()
        assertEquals(BackupPage.Review, model.state.value.page)

        model.restore()
        advanceUntilIdle()

        assertEquals(BackupPage.Restored, model.state.value.page)
        coVerify(exactly = 1) { store.selectRestoredWallet(7L, selection.value) }
    }

    @Test
    fun quickRelockWhileImportingCancelsWorkAndClosesTheArchive() = runTest(dispatcher) {
        stubBackup()
        val started = CompletableDeferred<WalletArchive>()
        coEvery { importer.restore(any(), setOf(address), false, null, any()) } coAnswers {
            started.complete(firstArg())
            awaitCancellation()
        }

        openBackup()
        model.restore()
        val opened = started.await()
        assertTrue(opened.signingSeed.any { it != 0.toByte() })

        lock.lock()
        lock.unlock()
        advanceUntilIdle()

        assertEquals(BackupPage.Restore, model.state.value.page)
        assertFalse(model.state.value.busy)
        assertNotNull(model.state.value.error)
        assertTrue(opened.signingSeed.all { it == 0.toByte() })
        assertTrue(opened.entries.single().entropy.all { it == 0.toByte() })
        coVerify(exactly = 1) { importer.restore(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { store.selectRestoredWallet(any(), any()) }
    }

    @Test
    fun theSameMergePromptCannotBeConfirmedAgainEvenWhileWaitingForApproval() = runTest(dispatcher) {
        stubBackup()
        val offer = ProfileMergeOffer("test-offer", 1, requiresApproval = true, hasRecoveryFile = false)
        val serverReply = CompletableDeferred<Unit>()
        coEvery { importer.restore(any(), setOf(address), false, null, any()) } throws ProfileMergeRequired(offer)
        coEvery { importer.restore(any(), setOf(address), false, offer.token, any()) } coAnswers {
            serverReply.await()
            throw ProfileAccessRequired(RestoreAdmission.Waiting)
        }

        openBackup()
        model.restore()
        advanceUntilIdle()
        val prompt = requireNotNull(model.state.value.merge)

        model.confirmMerge(prompt)
        model.confirmMerge(prompt)
        runCurrent()
        coVerify(exactly = 1) { importer.restore(any(), any(), any(), offer.token, any()) }

        serverReply.complete(Unit)
        advanceUntilIdle()
        assertTrue(model.state.value.waiting)
        model.confirmMerge(prompt)
        advanceUntilIdle()
        coVerify(exactly = 1) { importer.restore(any(), any(), any(), offer.token, any()) }

        coEvery { importer.restore(any(), setOf(address), false, offer.token, any()) } returns 7L
        model.restore()
        advanceUntilIdle()

        assertEquals(BackupPage.Restored, model.state.value.page)
        assertNull(model.state.value.merge)
        coVerify(exactly = 2) { importer.restore(any(), any(), any(), offer.token, any()) }
        coVerify(exactly = 1) { store.selectRestoredWallet(7L, selection.value) }
    }

    private fun isCurrent(access: WalletSession): Boolean =
        selection.value === access.wallet && lock.unlockedSession.value === access.unlock

    private fun stubBackup() {
        val entry = WalletEntry("Test wallet", address, ByteArray(16) { 1 }, (1..6).toList(), emptyList())
        val bytes = WalletArchive(1L, listOf(entry), null).use { archive ->
            WalletFile.derive(password).use(archive::seal)
        }
        every { documents.read(uri) } returns bytes
    }

    private suspend fun launchPicker(): Pair<PickBackup, WalletDocumentAccess.Request> {
        model.choose(drive = false)
        val pick = model.picker.first()
        assertFalse(pick.create)

        return pick to checkNotNull(model.documentLaunched(pick))
    }

    private suspend fun openBackup() {
        val (pick, request) = launchPicker()
        model.documentReturned(pick, request, uri)
        model.state.first { it.page == BackupPage.Unlock && !it.busy }
        model.password(password)
        model.state.first { it.page == BackupPage.Review && !it.busy }
        assertTrue(password.all { it == '\u0000' })
    }
}
