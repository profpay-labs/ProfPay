package com.profpay.wallet.backup

import androidx.room.withTransaction
import com.profpay.core.common.WalletSpace
import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.data.wallet.mapper.CentralAddressMapper.toEntity
import com.profpay.data.wallet.repository.local.ReserveKeyStorage
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.security.WalletSession
import javax.inject.Inject
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class BackupInventory(val wallets: List<BackupItem>, val reserve: String?)
internal class PreparedWallet(val entry: WalletEntry, val data: WalletAddressesData, val indices: List<Int>)

internal class WalletBackupStore @Inject constructor(
    private val db: AppDatabase,
    private val crypto: CryptoManager,
    private val reserveKeys: ReserveKeyStorage,
    private val central: CentralAddressLocalRepository,
    private val profiles: ProfileLocalRepository,
    private val creation: WalletCreationRepository,
    private val active: ActiveWalletManager,
    private val tron: TronAddressApi,
    private val lock: AppLockManager,
) {
    private val wallets get() = db.getWalletProfileDao()
    private val addresses get() = db.getAddressDao()

    fun isCurrent(access: WalletSession): Boolean =
        active.activeWalletSelection.value === access.wallet && lock.unlockedSession.value === access.unlock

    suspend fun requireAccess(access: WalletSession? = null) {
        currentCoroutineContext().ensureActive()
        check(WalletSpace.current == WalletSpace.Primary)

        if (access == null) {
            check(!lock.requiresUnlock())
        } else if (!isCurrent(access)) {
            throw BackupImportInterrupted()
        }
    }

    suspend fun inventory(access: WalletSession? = null): BackupInventory {
        requireAccess(access)
        val items = addresses.getGeneralAddresses().sortedBy { it.walletId }.map { root ->
            val name = checkNotNull(wallets.getWalletNameById(root.walletId))
            BackupItem(root.address, name, addresses.getWalletAddresses(root.walletId).size)
        }

        return BackupInventory(items, db.getCentralAddressDao().getCentralAddress()?.address)
    }

    suspend fun snapshot(selected: Set<String>, reserve: String?, access: WalletSession? = null): WalletArchive {
        requireAccess(access)
        val owner = profiles.getUserId()
        val entries = mutableListOf<WalletEntry>()
        var system: ReserveEntry? = null

        try {
            val roots = addresses.getGeneralAddresses().filter { it.address in selected }
            check(roots.size == selected.size && roots.isNotEmpty())
            for (root in roots.sortedBy { it.walletId }) {
                requireAccess(access)
                val rows = addresses.getWalletAddresses(root.walletId)
                val entry = readEntry(root, rows)
                entries.add(entry)
                verifyEntry(entry, rows)
            }

            if (reserve != null) {
                requireAccess(access)
                val current = checkNotNull(central.get())
                check(current.address == reserve)
                system = ReserveEntry(reserve, ByteUtils.parseHex(current.privateKey))
                systemAddress(system)
            }

            requireAccess(access)
            check(profiles.getUserId() == owner)
            requireAccess(access)

            return WalletArchive(owner, entries, system)
        } catch (failure: Throwable) {
            entries.forEach { it.entropy.fill(0) }
            system?.key?.fill(0)
            throw failure
        }
    }

    private suspend fun readEntry(root: AddressEntity, rows: List<AddressEntity>): WalletEntry {
        val name = checkNotNull(wallets.getWalletNameById(root.walletId))
        val visible = rows.filter { it.sotIndex > 0 }.sortedBy { it.sotIndex }
        check(visible.map { it.sotIndex.toInt() } == (1..6).toList())
        val archived = rows.filter { it.sotIndex < 0 }.map { it.sotDerivationIndex }.sorted()
        val cipher = wallets.getWalletCipherData(root.walletId)
        val entropy = crypto.decrypt(root.address, cipher.iv, cipher.cipherText)

        return WalletEntry(name, root.address, entropy, visible.map { it.sotDerivationIndex }, archived)
    }

    private suspend fun verifyEntry(entry: WalletEntry, rows: List<AddressEntity>) {
        entry.validate()
        check(rows.single { it.isGeneralAddress }.address == entry.address)
        check(rows.size == entry.item.addressCount)

        for (row in rows) {
            currentCoroutineContext().ensureActive()
            check(row.isGeneralAddress == (row.sotDerivationIndex == 0))
            val key = tron.deriveKeyAtIndex(entry.entropy, row.sotDerivationIndex.toLong())
            check(tron.publicKeyToAddress(key.publicKeyBytes) == row.address)
        }
    }

    fun systemAddress(entry: ReserveEntry): CentralAddressLocal {
        val public = EcdsaSigner.derivePublicKey(entry.key)
        check(tron.publicKeyToAddress(public) == entry.address)

        return CentralAddressLocal(
            address = entry.address, publicKey = ByteUtils.toHex(public), privateKey = ByteUtils.toHex(entry.key),
        )
    }

    suspend fun prepare(entry: WalletEntry, indices: List<Int>): PreparedWallet {
        entry.validateCurrentCells(indices)
        val slots = (listOf(0) + indices).withIndex().associate { it.value to it.index.toByte() }
        val maximum = indices.max()

        // Более старая копия не возвращает в оборот перевыпущенные соты.
        val restored = (0..maximum).map { index ->
            currentCoroutineContext().ensureActive()
            val derived = tron.deriveKeyAtIndex(entry.entropy, index.toLong())
            val address = checkNotNull(tron.publicKeyToAddress(derived.publicKeyBytes))
            WalletAddressesData.AddressData(address, derived.publicKeyHex, slots[index] ?: -1, index)
        }
        check(restored.first().address == entry.address)

        return PreparedWallet(entry, WalletAddressesData(entry.entropy, restored), indices)
    }

    suspend fun validateLocal(incoming: List<PreparedWallet>, reserve: CentralAddressLocal?) {
        requireAccess()
        if (reserve != null) {
            val stored = db.getCentralAddressDao().getCentralAddress()
            if (stored != null && stored.address != reserve.address) throw ReserveConflict()
        }

        for (wallet in incoming) {
            val root = addresses.getAddressEntityByAddress(wallet.entry.address) ?: continue
            check(root.isGeneralAddress && root.sotDerivationIndex == 0)
            for (row in addresses.getWalletAddresses(root.walletId)) {
                val derived = wallet.data.addresses.getOrNull(row.sotDerivationIndex)
                check(derived != null && derived.address == row.address)
                check(derived.sotIndex < 0 || derived.sotIndex == row.sotIndex)
            }
        }
    }

    suspend fun commit(
        incoming: List<PreparedWallet>,
        reserve: CentralAddressLocal?,
        verified: UserProfile,
        access: WalletSession,
    ): Long = db.withTransaction {
        validateLocal(incoming, reserve)
        requireAccess(access)
        profiles.create(verified)

        val ids = incoming.map { wallet ->
            requireAccess(access)
            saveWallet(wallet)
        }

        if (reserve != null) {
            requireAccess(access)
            saveReserve(reserve)
        }

        requireAccess(access)
        ids.first()
    }

    suspend fun selectRestoredWallet(id: Long, expected: ActiveWalletManager.Selection) {
        if (active.activeWalletSelection.value === expected && expected.walletId <= 0) {
            active.setActiveWallet(id)
        }
    }

    private suspend fun saveWallet(wallet: PreparedWallet): Long {
        val entry = wallet.entry
        val existing = addresses.getAddressEntityByAddress(entry.address)
        if (existing == null) {
            val id = creation.insertNewCryptoAddresses(wallet.data)
            wallets.updateNameById(id, entry.name)

            return id
        }

        val id = existing.walletId
        if (wallets.getWalletNameById(id) == null) {
            // Адреса и история удалённого кошелька остаются в Room под прежними идентификаторами.
            val encrypted = crypto.encrypt(entry.address, entry.entropy)
            wallets.insert(WalletProfileEntity(id, entry.name, encrypted.iv, encrypted.cipherText))
        }

        creation.synchronizeCells(id, entry.address, wallet.indices)
        return id
    }

    private suspend fun saveReserve(reserve: CentralAddressLocal) {
        val dao = db.getCentralAddressDao()
        val stored = dao.getCentralAddress()
        if (stored != null) {
            check(stored.address == reserve.address)
            val readable = central.get()
            if (readable != null) {
                check(reserve.privateKey.equals(readable.privateKey, ignoreCase = true))
                return
            }
        }

        val sealed = reserveKeys.encrypt(reserve.address, reserve.privateKey)
        if (stored == null) {
            check(dao.insertNewCentralAddress(reserve.toEntity(sealed)) > 0)
        } else {
            check(dao.encryptIfUnchanged(stored.centralId, stored.privateKey, sealed) == 1)
        }
    }
}

internal class ReserveConflict : Exception()
