package com.profpay.wallet.wallet

import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class RevealWalletSeed @Inject constructor(
    private val wallets: WalletProfileLocalRepository,
    private val addresses: AddressLocalRepository,
    private val activeWallets: ActiveWalletManager,
    private val lock: AppLockManager,
    private val crypto: CryptoManager,
    private val tron: TronAddressApi,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    @ConsistentCopyVisibility
    data class Access internal constructor(
        internal val selection: ActiveWalletManager.Selection,
        internal val session: AppLockManager.UnlockedSession,
    ) {
        val walletId get() = selection.walletId
    }

    val access = combine(activeWallets.activeWalletSelection, lock.unlockedSession) { selection, session ->
        if (selection.walletId > 0 && session != null) Access(selection, session) else null
    }

    fun allows(access: Access): Boolean =
        access.walletId > 0 &&
            activeWallets.activeWalletSelection.value === access.selection &&
            lock.unlockedSession.value === access.session

    suspend operator fun invoke(access: Access): String? = withContext(io) {
        if (!allows(access)) return@withContext null

        val alias = addresses.getGeneralAddressByWalletId(access.walletId)
        val data = wallets.getCipherData(access.walletId)

        ensureActive()
        if (!allows(access)) return@withContext null

        val entropy = crypto.decrypt(alias, data.iv, data.cipherText)
        val phrase = try {
            tron.getSeedPhraseByEntropy(entropy)
        } finally {
            entropy.fill(0)
        }

        ensureActive()
        phrase.takeIf { allows(access) }
    }
}
