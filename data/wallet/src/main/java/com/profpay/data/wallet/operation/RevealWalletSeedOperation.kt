package com.profpay.data.wallet.operation

import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.domain.wallet.usecase.RevealWalletSeed
import com.profpay.domain.wallet.usecase.RevealWalletSeed.Access
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class RevealWalletSeedOperation @Inject constructor(
    private val wallets: WalletProfileLocalRepository,
    private val addresses: AddressLocalRepository,
    private val activeWallets: ActiveWalletManager,
    private val lock: AppLockManager,
    private val crypto: CryptoManager,
    private val tron: TronAddressApi,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : RevealWalletSeed {
    private data class SessionAccess(
        val selection: ActiveWalletManager.Selection,
        val session: AppLockManager.UnlockedSession,
    ) : Access {
        override val walletId: Long get() = selection.walletId
    }

    override val access: Flow<Access?> =
        combine(activeWallets.activeWalletSelection, lock.unlockedSession) { selection, session ->
            if (selection.walletId > 0 && session != null) SessionAccess(selection, session) else null
        }

    override fun allows(access: Access): Boolean {
        val session = access as? SessionAccess ?: return false

        return session.walletId > 0 &&
            activeWallets.activeWalletSelection.value === session.selection &&
            lock.unlockedSession.value === session.session
    }

    override suspend fun invoke(access: Access): String? = withContext(io) {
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
