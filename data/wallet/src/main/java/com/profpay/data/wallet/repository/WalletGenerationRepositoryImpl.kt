package com.profpay.data.wallet.repository

import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.database.dao.wallet.AddressDao
import com.profpay.core.database.dao.wallet.WalletProfileDao
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.CryptoManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.data.wallet.mapper.AddressMapper.toLocal
import com.profpay.data.wallet.mapper.WalletGenerationMapper
import com.profpay.domain.wallet.exception.WalletError
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.WalletCipherData
import com.profpay.domain.wallet.repository.WalletGenerationRepository
import com.profpay.domain.wallet.repository.WalletRepository
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.withContext

class WalletGenerationRepositoryImpl @Inject constructor(
    private val addresses: TronAddressApi,
    private val walletRepository: WalletRepository,
    private val addressDao: AddressDao,
    private val profiles: WalletProfileDao,
    private val crypto: CryptoManager,
    private val network: NetworkMonitor,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : WalletGenerationRepository {

    private val _recoveryResult = MutableStateFlow<RecoveryResult>(RecoveryResult.Empty)
    override val recoveryResult = _recoveryResult.asStateFlow()

    override suspend fun generateNewWallet(): GeneratedWalletData = withContext(ioDispatcher) {
        WalletGenerationMapper.toGeneratedWalletData(addresses.generateAddressAndMnemonic())
    }

    override suspend fun recoverWalletFromMnemonic(mnemonic: String) = withContext(ioDispatcher) {
        val root = try {
            addresses.getGeneralAddressBySeedPhrase(mnemonic)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _recoveryResult.emit(RecoveryResult.InvalidMnemonic)
            return@withContext
        }

        val result = try {
            val saved = addressDao.getAddressEntityByAddress(root)

            when {
                saved == null -> importWallet(root, mnemonic)
                profiles.getWalletNameById(saved.walletId) != null -> RecoveryResult.RepeatingMnemonic
                else -> prepareLocalRecovery(saved, mnemonic)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            RecoveryResult.Error(error)
        }

        _recoveryResult.emit(result)
    }

    private suspend fun prepareLocalRecovery(root: AddressEntity, mnemonic: String): RecoveryResult.Success.Local {
        val stored = addressDao.getWalletAddresses(root.walletId)
        check(root.walletId > 0 && root.sotDerivationIndex == 0 && stored.singleOrNull { it.isGeneralAddress } == root)

        // Индексы определяет локальная история, включая архивные соты. В сеть ничего не отправляем.
        val entropy = addresses.recoveryKeysAndAddressBySeedPhrase(mnemonic, emptyList()).addressesWithKeysForM.entropy

        try {
            for (row in stored) {
                currentCoroutineContext().ensureActive()
                check(row.blockchainName == TokenType.TRX.blockchainName && row.sotDerivationIndex >= 0)

                val derived = addresses.deriveKeyAtIndex(entropy, row.sotDerivationIndex.toLong())
                check(derived.publicKeyHex.equals(row.publicKey, ignoreCase = true))
                check(addresses.publicKeyToAddress(derived.publicKeyBytes) == row.address)
            }

            val encrypted = crypto.encrypt(root.address, entropy)

            return RecoveryResult.Success.Local(
                walletId = root.walletId,
                addresses = stored.map { it.toLocal() },
                cipher = WalletCipherData(encrypted.iv, encrypted.cipherText),
            )
        } finally {
            entropy.fill(0)
        }
    }

    private suspend fun importWallet(address: String, mnemonic: String): RecoveryResult {
        if (network.state.value.issue != null) return RecoveryResult.Error(IOException("Wallet service unavailable"))

        return walletRepository.getWalletData(address).fold(
            onSuccess = { wallet ->
                val indices = wallet.derivedIndices.filterNot { it == 0 }
                require(indices.distinct().size == 6 && indices.size == 6 && indices.all { it in 1..998 })

                val recovered = addresses.recoveryKeysAndAddressBySeedPhrase(mnemonic, indices)
                RecoveryResult.Success.Import(WalletGenerationMapper.toRecoveredAddressData(recovered), wallet.userId)
            },
            onFailure = { error ->
                when {
                    error is CancellationException -> throw error
                    error is WalletError.AddressNotFound -> {
                        val generated = addresses.generateNextAddressGroup(mnemonic)
                        RecoveryResult.Success.Import(WalletGenerationMapper.toRecoveredAddressData(generated), null)
                    }
                    else -> RecoveryResult.Error(error)
                }
            },
        )
    }

    override fun clearRecoveryResult() {
        val old = _recoveryResult.getAndUpdate { RecoveryResult.Empty }
        if (old is RecoveryResult.Success.Import) old.addressData.entropy.fill(0)
    }
}
