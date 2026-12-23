package com.profpay.data.wallet.operation

import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.CryptoManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.GeneralAddressUpdateParams
import com.profpay.domain.wallet.model.SotAddressParams
import com.profpay.domain.wallet.model.UpdateDerivedIndexParams
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.domain.wallet.usecase.ReplaceSot
import com.profpay.domain.wallet.usecase.ReplaceSot.Outcome
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class ReplaceSotOperation @Inject constructor(
    private val addresses: AddressLocalRepository,
    private val profiles: ProfileLocalRepository,
    private val walletProfiles: WalletProfileLocalRepository,
    private val wallets: ActiveWalletManager,
    private val remote: WalletRepository,
    private val storage: WalletCreationRepository,
    private val history: WalletHistorySync,
    private val crypto: CryptoManager,
    private val tron: TronAddressApi,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ReplaceSot {
    override suspend fun invoke(cell: WalletAddressLocal): Outcome = withContext(ioDispatcher) {
        val walletId = cell.walletId
        check(walletId == wallets.activeWalletId && cell.sotIndex in 1..6)

        val root = addresses.getGeneralAddressByWalletId(walletId)
        val slot = cell.sotIndex - 1

        try {
            // После неизвестного результата предыдущей замены сначала читаем текущее состояние.
            val current = loadIndices(root)
            check(walletId == wallets.activeWalletId)

            storage.synchronizeCells(walletId, root, current)
            if (current[slot] != cell.sotDerivationIndex) return@withContext Outcome.ChangedElsewhere

            val next = current.max() + 1
            require(next <= 998)

            val change = prepare(cell, root, next)
            check(walletId == wallets.activeWalletId)

            val response = remote.updateDerivedIndex(change)
            val failure = response.exceptionOrNull()
            if (failure is CancellationException) throw failure

            val confirmed = if (response.isSuccess) {
                current.toMutableList().apply { set(slot, next) }
            } else {
                loadIndices(root)
            }

            storage.synchronizeCells(walletId, root, confirmed)

            when (confirmed[slot]) {
                next -> Outcome.Replaced
                cell.sotDerivationIndex -> Outcome.Unconfirmed
                else -> Outcome.ChangedElsewhere
            }
        } finally {
            if (walletId == wallets.activeWalletId) history.requestBalanceRefresh(walletId)
        }
    }

    private suspend fun loadIndices(root: String): List<Int> {
        val indices = remote.getWalletData(root).getOrThrow().derivedIndices.filterNot { it == 0 }
        require(indices.size == 6 && indices.distinct().size == 6 && indices.all { it in 1..998 })

        return indices
    }

    private suspend fun prepare(cell: WalletAddressLocal, root: String, next: Int): UpdateDerivedIndexParams {
        val cipher = walletProfiles.getCipherData(cell.walletId)
        val entropy = crypto.decrypt(root, cipher.iv, cipher.cipherText)
        val key = try {
            tron.deriveKeyAtIndex(entropy, next.toLong())
        } finally {
            entropy.fill(0)
        }

        val address = checkNotNull(tron.publicKeyToAddress(key.publicKeyBytes))

        return UpdateDerivedIndexParams(
            appId = profiles.getAppId(),
            oldSotAddress = cell.address,
            newSotAddress = SotAddressParams(address, key.publicKeyHex, cell.sotIndex, next),
            generalAddress = GeneralAddressUpdateParams(root, cell.sotDerivationIndex, next),
        )
    }
}
