package com.profpay.data.wallet.security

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
import com.profpay.core.security.backup.AUTO_BACKUP_ALIAS
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.data.wallet.repository.local.ReserveKeyStorage
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.security.repository.EmergencyAccess
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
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
) : EmergencyAccess {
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

    override suspend fun secondaryWalletReady(): Boolean = store.data.first()[READY] == true

    override suspend fun armed(): Boolean = writes.withLock {
        val expected = store.data.first()[ARMED] ?: return@withLock false
        val valid = db.withTransaction {
            db.getWalletProfileDao().hasAnyWalletProfile() && inventory().digest == expected
        }

        if (!valid) {
            store.edit { if (it[ARMED] == expected) it.remove(ARMED) }
        }

        valid
    }

    override suspend fun disarm(requireAccess: () -> Unit) {
        check(WalletSpace.current == WalletSpace.Primary)
        store.edit {
            requireAccess()
            it.remove(ARMED)
        }
    }

    override suspend fun beginVerification(): EmergencyAccess.Verification = withContext(io) {
        check(WalletSpace.current == WalletSpace.Primary && pins.enabled())
        check(secondaryWalletReady()) { "Secondary wallet unavailable" }

        db.withTransaction { BackupCheck(inventory()) }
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

    private inner class BackupCheck(
        private val snapshot: KeyInventory,
    ) : EmergencyAccess.Verification {
        private var verified = 0
        private var reserveVerified = snapshot.central == null

        private val nextRoot get() = snapshot.roots.getOrNull(verified)
        override val nextAddress get() = nextRoot?.address
        override val complete get() = nextRoot == null && reserveVerified

        override suspend fun verifyPhrase(phrase: String): Unit = withContext(io) {
            val root = nextRoot ?: return@withContext
            require(tron.getGeneralAddressBySeedPhrase(phrase) == root.address)
            require(root == nextRoot)

            verified++
        }

        override suspend fun verifyReserve(bytes: ByteArray) = withContext(io) {
            val expected = snapshot.central ?: error("No reserve")
            require(nextRoot == null && bytes.size in 1..256)

            val address = bytes.decodeToString(0, minOf(60, bytes.size)).split('|').getOrNull(1)
            val root = snapshot.roots.single { it.address == address }
            val secret = keys.resolve(addresses.getGeneralAddressEntityByWalletId(root.id))

            try {
                val restored = reserveKeys.open(root.address, secret, bytes)
                require(restored.address == expected && nextRoot == null)

                reserveVerified = true
            } finally {
                secret.fill(0)
            }
        }

        override suspend fun arm(requireAccess: () -> Unit): Unit = withContext(io) {
            check(WalletSpace.current == WalletSpace.Primary && pins.enabled() && complete)

            writes.withLock {
                db.withTransaction {
                    val current = inventory()
                    require(current == snapshot)

                    store.edit {
                        check(it[READY] == true && it[PENDING] == null)
                        requireAccess()
                        it[ARMED] = current.digest
                    }
                }
            }
        }
    }

    private companion object {
        val READY = booleanPreferencesKey("secondary_wallet_present")
        val ARMED = stringPreferencesKey("verified_primary_keyset")
        val PENDING = stringPreferencesKey("pending_key_removal")
    }
}

private data class BackupRoot(
    val id: Long,
    val address: String,
)

private data class KeyInventory(
    val roots: List<BackupRoot>,
    val central: String?,
    val digest: String,
)
