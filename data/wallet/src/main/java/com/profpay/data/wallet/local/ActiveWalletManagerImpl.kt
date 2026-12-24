package com.profpay.data.wallet.local

import android.database.sqlite.SQLiteException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.room.withTransaction
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.ActiveWalletSelection
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.ActiveWalletManager.Companion.NO_WALLET_ID
import com.profpay.domain.wallet.exception.WalletSelectionUnavailable
import com.profpay.domain.wallet.exception.WalletStorageFailure
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class ActiveWalletManagerImpl @Inject constructor(
    private val legacyPreferences: DataStore<Preferences>,
    private val database: AppDatabase,
) : ActiveWalletManager {
    private val addresses = database.getAddressDao()
    private val profiles = database.getWalletProfileDao()
    private val storedSelection = database.getActiveWalletSelectionDao()

    private val selectionMutex = Mutex()
    private val selectedWallet = MutableStateFlow(ActiveWalletManager.Selection(NO_WALLET_ID))
    private val selectedId = MutableStateFlow(NO_WALLET_ID)

    override val activeWalletSelection = selectedWallet.asStateFlow()
    override val activeWalletIdFlow = selectedId.asStateFlow()
    override val activeWalletId: Long get() = selectedWallet.value.walletId

    override suspend fun restoreSelection() = updateSelection {
        val preferred = readStoredOrLegacySelection()
        commitSelection { resolveSelection(preferred) }
    }

    override suspend fun setActiveWallet(walletId: Long) = updateSelection {
        commitSelection {
            if (walletId == NO_WALLET_ID) return@commitSelection null

            if (walletId !in addresses.selectableWalletIds()) throw WalletSelectionUnavailable()

            walletId
        }
    }

    override suspend fun deleteWallet(walletId: Long) = updateSelection {
        val preferred = readStoredOrLegacySelection()
        commitSelection {
            profiles.deleteWalletProfile(walletId)
            resolveSelection(preferred)
        }
    }

    override fun hasActiveWallet(): Boolean = activeWalletId > 0

    private suspend fun updateSelection(change: suspend () -> Unit) = selectionMutex.withLock {
        try {
            change()
        } catch (failure: SQLiteException) {
            throw WalletStorageFailure(failure)
        }
    }

    private suspend fun readStoredOrLegacySelection(): Long? {
        val saved = storedSelection.current()
        if (saved != null) return saved.walletId

        // Наличие строки означает, что прежний выбор из DataStore уже перенесён.
        return legacyPreferences.data.first()[KEY_ACTIVE_WALLET_ID]
    }

    private suspend fun resolveSelection(preferred: Long?): Long? {
        val ids = addresses.selectableWalletIds()

        return preferred?.takeIf { it in ids } ?: ids.firstOrNull()
    }

    private suspend fun commitSelection(change: suspend () -> Long?) {
        currentCoroutineContext().ensureActive()

        // После фиксации выбор публикуется даже при закрытии экрана, который запустил операцию.
        withContext(NonCancellable) {
            val walletId = database.withTransaction {
                val next = change()
                storedSelection.save(ActiveWalletSelection(next))

                next
            }

            publishSelection(walletId ?: NO_WALLET_ID)
        }
    }

    private fun publishSelection(walletId: Long) {
        if (activeWalletId == walletId) return

        selectedWallet.value = ActiveWalletManager.Selection(walletId)
        selectedId.value = walletId
    }

    private companion object {
        val KEY_ACTIVE_WALLET_ID = longPreferencesKey("active_wallet_id")
    }
}
