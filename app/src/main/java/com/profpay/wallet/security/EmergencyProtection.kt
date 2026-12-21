package com.profpay.wallet.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.withTransaction
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.database.AppDatabase
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.data.wallet.repository.local.ReserveKeyStorage
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.backup.AUTO_BACKUP_ALIAS
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Singleton
class EmergencyProtection @Inject constructor(
    private val db: AppDatabase,
    private val crypto: CryptoManager,
    private val keys: PrivateKeyProvider,
    private val addresses: AddressLocalRepository,
    private val reserveKeys: ReserveKeyStorage,
    private val tron: TronAddressApi,
    private val pins: PinManagerImpl,
    @param:Named("access") private val store: DataStore<Preferences>,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    private val writes = Mutex()

    suspend fun observeSecondaryWallet() {
        check(WalletSpace.current == WalletSpace.Secondary)
        db.getWalletProfileDao().observeWalletsCount().distinctUntilChanged().collect { count ->
            store.edit {
                it[READY] = count > 0
                if (count == 0) it.remove(ARMED)
            }
        }
    }

    suspend fun secondaryWalletReady(): Boolean = store.data.first()[READY] == true

    suspend fun armed(): Boolean = writes.withLock {
        val expected = store.data.first()[ARMED] ?: return@withLock false
        val valid = db.withTransaction {
            db.getWalletProfileDao().hasAnyWalletProfile() && inventory().digest == expected
        }

        if (!valid) {
            store.edit { if (it[ARMED] == expected) it.remove(ARMED) }
        }

        valid
    }

    suspend fun disarm(requireAccess: () -> Unit = {}) {
        check(WalletSpace.current == WalletSpace.Primary)
        store.edit {
            requireAccess()
            it.remove(ARMED)
        }
    }

    suspend fun beginVerification(): BackupCheck = withContext(io) {
        check(WalletSpace.current == WalletSpace.Primary && pins.enabled())
        check(secondaryWalletReady()) { "Secondary wallet unavailable" }

        db.withTransaction { BackupCheck(inventory()) }
    }

    suspend fun verifyPhrase(check: BackupCheck, phrase: String) = withContext(io) {
        val root = check.nextRoot ?: return@withContext
        require(tron.getGeneralAddressBySeedPhrase(phrase) == root.address)

        check.confirm(root)
    }

    suspend fun verifyReserve(check: BackupCheck, bytes: ByteArray) = withContext(io) {
        val expected = check.inventory.central ?: error("No reserve")
        require(check.nextRoot == null && bytes.size in 1..256)
        val address = bytes.decodeToString(0, minOf(60, bytes.size)).split('|').getOrNull(1)
        val root = check.inventory.roots.single { it.address == address }
        val secret = keys.resolve(addresses.getGeneralAddressEntityByWalletId(root.id))

        try {
            val restored = reserveKeys.open(root.address, secret, bytes)
            require(restored.address == expected)
            check.confirmReserve(restored.address)
        } finally {
            secret.fill(0)
        }
    }

    suspend fun arm(check: BackupCheck, requireAccess: () -> Unit = {}): Unit = withContext(io) {
        check(WalletSpace.current == WalletSpace.Primary && pins.enabled() && check.complete)

        writes.withLock {
            db.withTransaction {
                val current = inventory()
                require(current == check.inventory)

                store.edit {
                    check(it[READY] == true && it[PENDING] == null)
                    requireAccess()
                    it[ARMED] = current.digest
                }
            }
        }
    }

    // Вызывается только после успешной проверки второго PIN на экране входа.
    suspend fun trigger() = withContext(io + NonCancellable) {
        check(WalletSpace.current == WalletSpace.Primary)
        writes.withLock {
            if (!pins.enabled()) return@withLock

            store.edit { prefs ->
                val expected = prefs[ARMED] ?: return@edit
                prefs.remove(ARMED)

                if (prefs[READY] == true) prefs[PENDING] = expected
            }

            completeDeletion()
        }
    }

    suspend fun finishPending() {
        if (WalletSpace.current == WalletSpace.Primary) {
            withContext(io) { writes.withLock { completeDeletion() } }
        }
    }

    private suspend fun completeDeletion() {
        val expected = store.data.first()[PENDING] ?: return

        // Keystore нельзя откатить вместе с Room. При прерывании повторяем удаление тех же
        // ключей до создания экрана кошелька. Новые ключи без повторной проверки не затрагиваем.
        db.withTransaction {
            if (!db.getWalletProfileDao().hasAnyWalletProfile()) return@withTransaction
            val snapshot = inventory()
            if (snapshot.digest != expected) return@withTransaction

            crypto.deleteKey(AUTO_BACKUP_ALIAS)
            check(!crypto.hasKey(AUTO_BACKUP_ALIAS))

            for (root in snapshot.roots) {
                crypto.deleteKey(root.address)
                check(!crypto.hasKey(root.address))
            }
            snapshot.central?.let(reserveKeys::removeKey)

            // Адреса и операции остаются привязаны к исходным ID для повторного импорта.
            for (root in snapshot.roots) {
                db.getWalletProfileDao().deleteWalletProfile(root.id)
            }
        }

        store.edit { it.remove(PENDING) }
    }

    private suspend fun inventory(): KeyInventory {
        val rows = db.getAddressDao().getGeneralAddresses().sortedBy { it.walletId }
        check(rows.isNotEmpty() && rows.size == db.getWalletProfileDao().getWalletsCount())

        val digest = MessageDigest.getInstance("SHA-256")
        val roots = rows.map { row ->
            val cipher = db.getWalletProfileDao().getWalletCipherData(row.walletId)
            digest.update("${row.walletId}:${row.address}:".encodeToByteArray())
            digest.update(cipher.iv)
            digest.update(cipher.cipherText)

            BackupRoot(row.walletId, row.address)
        }

        val reserves = db.getCentralAddressDao().all()
        check(reserves.size <= 1)
        val central = reserves.singleOrNull()
        if (central != null) {
            check(reserveKeys.isEncrypted(central.privateKey))
            digest.update(central.address.encodeToByteArray())
            digest.update(central.privateKey.encodeToByteArray())
        }

        return KeyInventory(roots, central?.address, Base64.getEncoder().encodeToString(digest.digest()))
    }

    private companion object {
        val READY = booleanPreferencesKey("secondary_wallet_present")
        val ARMED = stringPreferencesKey("verified_primary_keyset")
        val PENDING = stringPreferencesKey("pending_key_removal")
    }
}

data class BackupRoot(
    val id: Long,
    val address: String
)

internal data class KeyInventory(
    val roots: List<BackupRoot>,
    val central: String?,
    val digest: String
)

class BackupCheck internal constructor(
    internal val inventory: KeyInventory
) {
    private var verified = 0
    private var reserveVerified = inventory.central == null

    val nextRoot get() = inventory.roots.getOrNull(verified)
    val complete get() = nextRoot == null && reserveVerified

    internal fun confirm(root: BackupRoot) {
        require(root == nextRoot)
        verified++
    }

    internal fun confirmReserve(address: String) {
        require(nextRoot == null && address == inventory.central)
        reserveVerified = true
    }
}
