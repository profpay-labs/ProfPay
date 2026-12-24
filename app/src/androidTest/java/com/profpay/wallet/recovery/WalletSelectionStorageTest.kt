package com.profpay.wallet.recovery

import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.data.wallet.local.ActiveWalletManagerImpl
import com.profpay.domain.wallet.ActiveWalletManager.Companion.NO_WALLET_ID
import com.profpay.domain.wallet.exception.WalletSelectionUnavailable
import com.profpay.domain.wallet.exception.WalletStorageFailure
import java.util.UUID
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito

class WalletSelectionStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun failedSelectionWriteRollsBackDeletionAndKeepsThePublishedSelection(): Unit = runBlocking {
        val name = "wallet-selection-${UUID.randomUUID()}"

        try {
            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { db ->
                val manager = ActiveWalletManagerImpl(legacySelection(1), db)
                addWallets(db, 1, 2)
                manager.restoreSelection()
                val original = manager.activeWalletSelection.value

                val sql = db.openHelper.writableDatabase
                for (event in listOf("INSERT", "UPDATE")) {
                    sql.execSQL(
                        """
                        CREATE TRIGGER reject_selection_$event BEFORE $event ON active_wallet
                        WHEN NEW.wallet_id = 2 BEGIN
                            SELECT RAISE(ABORT, 'test write failure');
                        END
                        """.trimIndent(),
                    )
                }

                val failure = runCatching { manager.deleteWallet(1) }.exceptionOrNull()
                assertTrue(failure is WalletStorageFailure)
                assertTrue(failure?.cause is SQLiteConstraintException)
                val failedSwitch = runCatching { manager.setActiveWallet(2) }.exceptionOrNull()
                assertTrue(failedSwitch is WalletStorageFailure)
                assertTrue(failedSwitch?.cause is SQLiteConstraintException)
                assertSame(original, manager.activeWalletSelection.value)
                assertEquals(1L, manager.activeWalletIdFlow.value)
                assertEquals(1L, db.getActiveWalletSelectionDao().current()?.walletId)
                assertNotNull(db.getWalletProfileDao().getWalletNameById(1))

                for (event in listOf("INSERT", "UPDATE")) {
                    sql.execSQL("DROP TRIGGER reject_selection_$event")
                }
                manager.deleteWallet(1)
                assertNull(db.getWalletProfileDao().getWalletNameById(1))
                assertEquals(2L, manager.activeWalletIdFlow.value)
            }

            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { reopened ->
                val restored = ActiveWalletManagerImpl(legacySelection(1), reopened)
                restored.restoreSelection()

                assertEquals(2L, restored.activeWalletId)
                assertNull(reopened.getWalletProfileDao().getWalletNameById(1))
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun concurrentSwitchToAnotherWalletWinsInEitherOrder() = runBlocking {
        for (deleteFirst in listOf(true, false)) {
            withDatabase(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()) { db ->
                addWallets(db, 1, 2, 3)
                val manager = ActiveWalletManagerImpl(legacySelection(1), db)
                manager.restoreSelection()

                withTimeout(5_000) {
                    // UNDISPATCHED задаёт порядок входа в менеджер до первой приостановки.
                    val first = async(start = CoroutineStart.UNDISPATCHED) {
                        if (deleteFirst) manager.deleteWallet(1) else manager.setActiveWallet(3)
                    }
                    val second = async(start = CoroutineStart.UNDISPATCHED) {
                        if (deleteFirst) manager.setActiveWallet(3) else manager.deleteWallet(1)
                    }
                    first.await()
                    second.await()
                }

                assertNull(db.getWalletProfileDao().getWalletNameById(1))
                assertEquals(3L, db.getActiveWalletSelectionDao().current()?.walletId)
                assertEquals(3L, manager.activeWalletIdFlow.value)
            }
        }
    }

    @Test
    fun concurrentSwitchCannotSelectTheWalletBeingDeleted() = runBlocking {
        for (deleteFirst in listOf(true, false)) {
            withDatabase(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()) { db ->
                addWallets(db, 1, 2)
                val manager = ActiveWalletManagerImpl(legacySelection(1), db)
                manager.restoreSelection()
                val original = manager.activeWalletSelection.value

                withTimeout(5_000) {
                    if (deleteFirst) {
                        val deletion = async(start = CoroutineStart.UNDISPATCHED) { manager.deleteWallet(2) }
                        val failure = runCatching { manager.setActiveWallet(2) }.exceptionOrNull()
                        deletion.await()

                        assertTrue(failure is WalletSelectionUnavailable)
                        assertSame(original, manager.activeWalletSelection.value)
                    } else {
                        val switching = async(start = CoroutineStart.UNDISPATCHED) { manager.setActiveWallet(2) }
                        manager.deleteWallet(2)
                        switching.await()
                    }
                }

                assertNull(db.getWalletProfileDao().getWalletNameById(2))
                assertEquals(1L, db.getActiveWalletSelectionDao().current()?.walletId)
                assertEquals(1L, manager.activeWalletIdFlow.value)
            }
        }
    }

    @Test
    fun firstRoomSelectionUsesLegacyValueOnceAndKeepsAnExplicitlyEmptySelection() = runBlocking {
        withDatabase(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()) { db ->
            addWallets(db, 1, 2)

            val manager = ActiveWalletManagerImpl(legacySelection(2), db)
            manager.restoreSelection()
            assertEquals(2L, manager.activeWalletId)

            manager.deleteWallet(1)
            manager.deleteWallet(2)
            val stored = db.getActiveWalletSelectionDao().current()
            assertNotNull(stored)
            assertNull(stored?.walletId)
            assertEquals(NO_WALLET_ID, manager.activeWalletIdFlow.value)

            addWallets(db, 3, 4)
            val reopened = ActiveWalletManagerImpl(legacySelection(4), db)
            reopened.restoreSelection()

            assertEquals(3L, reopened.activeWalletId)
        }
    }

    private suspend fun withDatabase(db: AppDatabase, test: suspend (AppDatabase) -> Unit) {
        try {
            test(db)
        } finally {
            db.close()
        }
    }

    private suspend fun addWallets(db: AppDatabase, vararg ids: Long) {
        for (id in ids) {
            db.getWalletProfileDao().insert(WalletProfileEntity(id, "Wallet $id", byteArrayOf(1), byteArrayOf(2)))
            db.getAddressDao().insert(
                AddressEntity(null, id, "Tron", "address-$id", "public-$id", true, 0, 0),
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun legacySelection(id: Long): DataStore<Preferences> {
        val store = Mockito.mock(DataStore::class.java) as DataStore<Preferences>
        val stored = preferencesOf(longPreferencesKey("active_wallet_id") to id)
        Mockito.`when`(store.data).thenReturn(flowOf(stored))

        return store
    }
}
