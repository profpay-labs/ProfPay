package com.profpay.data.wallet.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.profpay.core.database.dao.wallet.AddressDao
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.ActiveWalletManager.Companion.NO_WALLET_ID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class ActiveWalletManagerImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val addresses: AddressDao,
) : ActiveWalletManager {
    private val selection = Mutex()
    private val selected = MutableStateFlow(NO_WALLET_ID)

    override val activeWalletIdFlow = selected.asStateFlow()
    override val activeWalletId: Long get() = selected.value

    override suspend fun restoreSelection() = selection.withLock {
        val saved = dataStore.data.first()[KEY_ACTIVE_WALLET_ID]
        val ids = addresses.getGeneralAddresses().map { it.walletId }

        // Старые установки могли пользоваться первым кошельком без записи в DataStore.
        selected.value = saved?.takeIf { it in ids } ?: ids.minOrNull() ?: NO_WALLET_ID
    }

    override suspend fun setActiveWallet(walletId: Long) = selection.withLock {
        dataStore.edit { it[KEY_ACTIVE_WALLET_ID] = walletId }
        selected.value = walletId
    }

    override fun hasActiveWallet(): Boolean = activeWalletId > 0

    private companion object {
        val KEY_ACTIVE_WALLET_ID = longPreferencesKey("active_wallet_id")
    }
}
