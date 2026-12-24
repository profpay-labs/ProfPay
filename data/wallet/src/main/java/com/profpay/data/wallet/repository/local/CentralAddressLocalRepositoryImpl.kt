package com.profpay.data.wallet.repository.local

import android.util.Log
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.database.dao.wallet.CentralAddressDao
import com.profpay.core.database.dao.wallet.CentralAddressMetadata
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.data.wallet.mapper.CentralAddressMapper.toEntity
import com.profpay.data.wallet.mapper.CentralAddressMapper.toLocal
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import java.math.BigInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class CentralAddressLocalRepositoryImpl @Inject constructor(
    private val dao: CentralAddressDao,
    private val keys: ReserveKeyStorage,
    private val addresses: AddressLocalRepository,
    private val privateKeys: PrivateKeyProvider,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : CentralAddressLocalRepository {
    private val writes = Mutex()

    override suspend fun migrateLegacyKey() = writes.withLock {
        for (row in dao.all()) {
            if (keys.isEncrypted(row.privateKey)) continue

            val encrypted = keys.encrypt(row.address, row.privateKey)
            check(dao.encryptIfUnchanged(row.centralId, row.privateKey, encrypted) == 1)
        }
    }

    override suspend fun create(): Unit = writes.withLock {
        check(!dao.isCentralAddressExists())
        insertIfEmpty(keys.generate())
    }

    override suspend fun insert(centralAddress: CentralAddressLocal): Long = writes.withLock {
        insertIfEmpty(centralAddress)
    }

    private suspend fun insertIfEmpty(central: CentralAddressLocal): Long {
        check(!dao.isCentralAddressExists())

        val encrypted = keys.encrypt(central.address, central.privateKey)
        val id = dao.insertNewCentralAddress(central.toEntity(encrypted))
        check(id > 0)

        return id
    }

    override suspend fun restoreFromWalletBackup(reserve: CentralAddressLocal) {
        val stored = dao.getCentralAddress()
        if (stored != null) {
            check(stored.address == reserve.address)
            val readable = stored.open()
            if (readable != null) {
                check(reserve.privateKey.equals(readable.privateKey, ignoreCase = true))
                return
            }
        }

        val sealed = keys.encrypt(reserve.address, reserve.privateKey)
        if (stored == null) {
            check(dao.insertNewCentralAddress(reserve.toEntity(sealed)) > 0)
        } else {
            check(dao.encryptIfUnchanged(stored.centralId, stored.privateKey, sealed) == 1)
        }
    }

    override suspend fun get(): CentralAddressLocal? = withContext(io) {
        dao.getCentralAddress()?.open()
    }

    override fun observeSummary(): Flow<CentralAddressSummary?> =
        dao.observeMetadata(ReserveKeyStorage.PREFIX).map { row ->
            row?.let { CentralAddressSummary(it.address, it.balance, it.keyAvailable()) }
        }.flowOn(io)

    private fun CentralAddressMetadata.keyAvailable(): Boolean = try {
        keys.keyAvailable(address, encrypted, storedKeyLength)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.w("SystemTRX", "Не удалось проверить наличие ключа (${error.javaClass.simpleName})")
        false
    }

    private fun CentralAddressEntity.open(): CentralAddressLocal? = try {
        toLocal(keys.decrypt(address, privateKey))
    } catch (error: Exception) {
        // Прочие кошельки и история остаются доступны. Наличие строки запрещает создание замены.
        Log.e("SystemTRX", "Системный ключ недоступен (${error.javaClass.simpleName})")
        null
    }

    override suspend fun exportBackup(walletId: Long): ByteArray = writes.withLock {
        val central = checkNotNull(get())
        val root = addresses.getGeneralAddressEntityByWalletId(walletId)
        val secret = privateKeys.resolve(root)

        try {
            keys.seal(root.address, secret, central)
        } finally {
            secret.fill(0)
        }
    }

    override suspend fun verifyBackup(walletId: Long, backup: ByteArray) = writes.withLock {
        val current = checkNotNull(get())
        val recovered = openBackup(walletId, backup)

        check(current.address == recovered.address)
        check(current.privateKey.equals(recovered.privateKey, ignoreCase = true))
    }

    override suspend fun restoreBackup(walletId: Long, backup: ByteArray): Unit = writes.withLock {
        val recovered = openBackup(walletId, backup)

        val existing = dao.getCentralAddress()
        if (existing == null) {
            insertIfEmpty(recovered)
        } else {
            check(existing.address == recovered.address)
            val readable = existing.open()

            if (readable == null) {
                // Возвращаем доступ к тому же адресу, не меняя его ID, публичный ключ или баланс.
                val encrypted = keys.encrypt(existing.address, recovered.privateKey)
                check(dao.encryptIfUnchanged(existing.centralId, existing.privateKey, encrypted) == 1)
            } else {
                check(readable.privateKey.equals(recovered.privateKey, ignoreCase = true))
            }
        }
    }

    private suspend fun openBackup(walletId: Long, backup: ByteArray): CentralAddressLocal {
        val root = addresses.getGeneralAddressEntityByWalletId(walletId)
        val secret = privateKeys.resolve(root)

        return try {
            keys.open(root.address, secret, backup)
        } finally {
            secret.fill(0)
        }
    }

    override suspend fun updateTrxBalance(balance: BigInteger) = dao.updateTrxBalance(balance)

    override suspend fun change(address: String, publicKey: String, privateKey: String) = writes.withLock {
        check(dao.all().size == 1)

        val encrypted = keys.encrypt(address, privateKey)
        dao.changeCentralAddress(address, publicKey, encrypted)
    }

    override suspend fun exists(): Boolean = dao.isCentralAddressExists()
}
