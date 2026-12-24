package com.profpay.data.wallet.repository

import androidx.room.withTransaction
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressActivationRequest
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.TokenEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.security.CryptoManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.data.wallet.mapper.AddressMapper.toLocal
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletRepository
import java.math.BigInteger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class WalletCreationRepositoryImpl @Inject constructor(
    private val profileLocalRepository: ProfileLocalRepository,
    private val cryptoManager: CryptoManager,
    private val database: AppDatabase,
    private val tron: TronAddressApi,
    private val remote: WalletRepository,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : WalletCreationRepository {

    override fun getWalletAlias(addressesData: WalletAddressesData): String? {
        return addressesData.addresses
            .firstOrNull { it.derivationIndex == 0 }
            ?.address
    }

    override suspend fun insertNewCryptoAddresses(
        addressesData: WalletAddressesData,
        profile: UserProfile?,
    ): Long {
        val walletAlias = getWalletAlias(addressesData)
            ?: throw IllegalStateException("Главный адрес кошелька не найден")

        val (iv, cipherText) = withContext(io) {
            cryptoManager.encrypt(walletAlias, addressesData.entropy)
        }

        val defaultTokenNames = TokenType.entries.map { it.tokenName }
        val blockchainName = TokenType.TRX.blockchainName

        val addressList = addressesData.addresses.map { addr ->
            AddressEntity(
                walletId = 0,
                blockchainName = blockchainName,
                address = addr.address,
                publicKey = addr.publicKey,
                isGeneralAddress = addr.derivationIndex == 0,
                sotIndex = addr.sotIndex,
                sotDerivationIndex = addr.derivationIndex,
            )
        }

        val wallet = WalletProfileEntity(name = "", iv = iv, cipherText = cipherText)

        return database.withTransaction {
            if (profile != null) profileLocalRepository.create(profile)

            database.insertWalletWithAddressesAndTokens(wallet, addressList, defaultTokenNames)
        }
    }

    override suspend fun restoreDeletedWallet(recovery: RecoveryResult.Success.Local) {
        database.withTransaction {
            val profiles = database.getWalletProfileDao()
            val id = recovery.walletId
            val stored = database.getAddressDao().getWalletAddresses(id)

            // Между проверкой фразы и подтверждением набор сот или сам профиль мог измениться.
            check(stored.isNotEmpty() && stored.map { it.toLocal() } == recovery.addresses)
            check(profiles.getWalletNameById(id) == null)

            // Возвращаем только профиль. Старые wallet_id и address_id связывают обе стороны переводов.
            profiles.insert(
                WalletProfileEntity(
                    id = id,
                    name = "Wallet $id",
                    iv = recovery.cipher.iv,
                    cipherText = recovery.cipher.cipherText,
                ),
            )
        }
    }

    override suspend fun repairIncompleteWallet(walletId: Long) {
        val addresses = database.getAddressDao()
        val stored = addresses.getWalletAddresses(walletId)
        val root = stored.single { it.isGeneralAddress }
        val visible = stored.filter { it.sotIndex >= 0 }

        if (visible.size == 7) {
            database.withTransaction { fillMissingTokens(stored) }
            return
        }

        check(visible.size < 7)
        val indices = remote.getWalletData(root.address).getOrThrow().derivedIndices.filterNot { it == 0 }
        require(indices.size == 6 && indices.distinct().size == 6 && indices.all { it in 1..998 })

        val cipher = database.getWalletProfileDao().getWalletCipherData(walletId)
        val entropy = cryptoManager.decrypt(root.address, cipher.iv, cipher.cipherText)
        val missing = try {
            deriveMissing(walletId, stored, indices, entropy)
        } finally {
            entropy.fill(0)
        }

        database.withTransaction {
            check(database.getWalletProfileDao().getWalletNameById(walletId) != null)
            check(addresses.getWalletAddresses(walletId) == stored)

            for (row in missing) addresses.insert(row)
            fillMissingTokens(addresses.getWalletAddresses(walletId))
        }
    }

    override suspend fun synchronizeCells(walletId: Long, owner: String, indices: List<Int>) {
        require(indices.size == 6 && indices.distinct().size == 6 && indices.all { it in 1..998 })
        val addresses = database.getAddressDao()
        val current = addresses.getSortedDerivationIndices(walletId)
        if (current == indices) return

        val stored = addresses.getWalletAddresses(walletId)
        val root = stored.single { it.isGeneralAddress }
        check(root.address == owner)

        val updated = assignSotSlots(stored, indices)

        val cipher = database.getWalletProfileDao().getWalletCipherData(walletId)
        val entropy = cryptoManager.decrypt(owner, cipher.iv, cipher.cipherText)
        val missing = try {
            deriveMissing(walletId, updated, indices, entropy)
        } finally {
            entropy.fill(0)
        }

        database.withTransaction {
            check(database.getWalletProfileDao().getWalletNameById(walletId) != null)
            if (addresses.getSortedDerivationIndices(walletId) == indices) return@withTransaction
            check(addresses.getWalletAddresses(walletId) == stored)

            for ((before, after) in stored.zip(updated)) {
                if (before.sotIndex != after.sotIndex) {
                    addresses.updateSotIndexByAddressId(after.sotIndex, checkNotNull(before.addressId))
                }
            }

            val added = missing.map { it.copy(addressId = addresses.insert(it)) }
            fillMissingTokens(added)
            check(addresses.getSortedDerivationIndices(walletId) == indices)

            val balances = added.flatMap { row ->
                TokenType.entries.map { BalanceRefresh(owner, row.address, it.tokenName) }
            }
            val sync = database.getWalletSyncDao()
            sync.enqueue(balances)

            // Записываем активные соты вместе с очередью, чтобы перезапуск не потерял активацию.
            val reserve = sync.central()
            if (reserve != null) {
                val requests = added.filter { it.sotIndex > 0 }.map { AddressActivationRequest(reserve, it.address) }
                database.getAddressActivationDao().enqueue(requests)
            }
        }
    }

    private fun assignSotSlots(stored: List<AddressEntity>, indices: List<Int>): List<AddressEntity> {
        // Разрешаем только переход вперёд. Устаревший ответ не должен вернуть архивную соту на экран.
        val maximum = stored.maxOf { it.sotDerivationIndex }
        val slots = indices.withIndex().associate { it.value to (it.index + 1).toByte() }

        return stored.map { row ->
            if (row.isGeneralAddress) return@map row

            val slot = slots[row.sotDerivationIndex] ?: (-1).toByte()
            check(slot < 0 || slot == row.sotIndex)
            if (row.sotIndex > 0 && slot < 0) check(indices[row.sotIndex - 1] > maximum)

            row.copy(sotIndex = slot)
        }
    }

    private fun deriveMissing(
        walletId: Long,
        stored: List<AddressEntity>,
        indices: List<Int>,
        entropy: ByteArray,
    ): List<AddressEntity> {
        val slots = (listOf(0) + indices).withIndex().associate { it.value to it.index.toByte() }
        val existing = stored.associateBy { it.sotDerivationIndex }
        check(existing.size == stored.size)

        // Не меняем индексы, уже занятые архивными или действующими сотами.
        for (row in stored) {
            val index = row.sotDerivationIndex
            check(index >= 0 && row.isGeneralAddress == (index == 0))
            check((slots[index] ?: (-1).toByte()) == row.sotIndex)

            val derived = tron.deriveKeyAtIndex(entropy, index.toLong())
            check(tron.publicKeyToAddress(derived.publicKeyBytes) == row.address)
        }

        return (1..indices.max()).filterNot(existing::containsKey).map { index ->
            val derived = tron.deriveKeyAtIndex(entropy, index.toLong())

            AddressEntity(
                walletId = walletId,
                blockchainName = TokenType.TRX.blockchainName,
                address = checkNotNull(tron.publicKeyToAddress(derived.publicKeyBytes)),
                publicKey = derived.publicKeyHex,
                isGeneralAddress = false,
                sotIndex = slots[index] ?: -1,
                sotDerivationIndex = index,
            )
        }
    }

    private suspend fun fillMissingTokens(rows: List<AddressEntity>) {
        val tokens = database.getTokenDao()
        for (row in rows) {
            val id = checkNotNull(row.addressId)
            val present = tokens.names(id)

            for (type in TokenType.entries) {
                if (type.tokenName !in present) {
                    tokens.insert(TokenEntity(addressId = id, tokenName = type.tokenName, balance = BigInteger.ZERO))
                }
            }
        }
    }
}
