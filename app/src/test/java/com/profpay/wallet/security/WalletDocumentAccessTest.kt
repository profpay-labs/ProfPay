package com.profpay.wallet.security

import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.DocumentAccessExpired
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.domain.wallet.ActiveWalletManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletDocumentAccessTest {
    private val lock = AppLockManager(mockk()).apply { unlock() }
    private val selection = MutableStateFlow(ActiveWalletManager.Selection(1L))
    private val wallets = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns selection
    }
    private val access = WalletDocumentAccess(wallets, lock)

    @Test
    fun lateResultCannotUnlockOrConsumeTheNewPicker() = runTest {
        val old = checkNotNull(access.begin(elapsedMillis = 100L))
        val current = checkNotNull(access.begin(elapsedMillis = 101L))
        val currentToken = checkNotNull(lock.pendingDocument.value)
        lock.onBackground()

        assertFalse(access.returned(old))
        access.cancel(old)
        assertSame(currentToken, lock.pendingDocument.value)
        assertTrue(lock.isLocked.value)

        assertTrue(access.returned(current))
        assertFalse(access.returned(current))
        lock.onForeground(elapsedMillis = 102L, deviceUnlocked = true)

        val granted = access.awaitSession(current)
        assertSame(currentToken, granted.unlock.returnedDocument)
        assertSame(selection.value, granted.selection)
    }

    @Test
    fun selectingTheOriginalWalletAgainStillInvalidatesItsOldPicker() = runTest {
        val request = checkNotNull(access.begin(elapsedMillis = 100L))
        lock.onBackground()

        selection.value = ActiveWalletManager.Selection(2L)
        selection.value = ActiveWalletManager.Selection(1L)

        assertFalse(access.returned(request))
        lock.onForeground(elapsedMillis = 101L, deviceUnlocked = true)
        assertTrue(lock.isLocked.value)

        val result = runCatching { access.awaitSession(request) }
        assertInstanceOf(DocumentAccessExpired::class.java, result.exceptionOrNull())
    }

    @Test
    fun walletChangeAfterResultPreventsAutomaticUnlock() = runTest {
        val request = checkNotNull(access.begin(elapsedMillis = 100L))
        lock.onBackground()
        assertTrue(access.returned(request))

        selection.value = ActiveWalletManager.Selection(2L)
        selection.value = ActiveWalletManager.Selection(1L)
        lock.onForeground(elapsedMillis = 101L, deviceUnlocked = true)

        assertTrue(lock.isLocked.value)
        val result = runCatching { access.awaitSession(request) }
        assertInstanceOf(DocumentAccessExpired::class.java, result.exceptionOrNull())
    }

    @Test
    fun manualUnlockCannotAuthorizeAPreviousResult() = runTest {
        val request = checkNotNull(access.begin(elapsedMillis = 100L))
        lock.onBackground()
        assertTrue(access.returned(request))

        val attempt = async { runCatching { access.awaitSession(request) } }
        runCurrent()
        assertFalse(attempt.isCompleted)

        lock.lock()
        lock.unlock()

        assertInstanceOf(DocumentAccessExpired::class.java, attempt.await().exceptionOrNull())
    }
}
