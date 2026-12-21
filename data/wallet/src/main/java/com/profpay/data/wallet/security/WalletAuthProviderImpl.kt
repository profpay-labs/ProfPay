package com.profpay.data.wallet.security

import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.database.dao.wallet.AddressDao
import com.profpay.core.database.dao.ProfileDao
import com.profpay.core.network.auth.SignedWalletRequest
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.network.auth.WalletInstallation
import com.profpay.core.security.InstallationSecret
import com.profpay.core.security.lock.AppLockManager
import com.profpay.data.wallet.mapper.AddressMapper.toLocal
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.wallet.ActiveWalletManager
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.future.future
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class WalletAuthProviderImpl @Inject constructor(
    addresses: AddressDao,
    private val active: ActiveWalletManager,
    private val keys: PrivateKeyProvider,
    private val lock: AppLockManager,
    private val profiles: ProfileDao,
    private val installationSecret: InstallationSecret,
) : WalletAuthProvider {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val root = active.activeWalletIdFlow
        .flatMapLatest(addresses::observeRoot)
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val profile = profiles.observeProfile().stateIn(scope, SharingStarted.Eagerly, null)

    override fun installation(): WalletInstallation? {
        val appId = profile.value?.appId ?: return null
        val secret = installationSecret.read() ?: return null

        return WalletInstallation(appId, secret)
    }

    override fun getWalletAddress(): String? = root.value?.takeIf { it.walletId == active.activeWalletId }?.address

    override fun hasWallet(): Boolean = getWalletAddress() != null

    override suspend fun awaitWalletAddress(walletId: Long): String? = withTimeoutOrNull(5_000) {
        root.first { it?.walletId == walletId }?.address?.takeIf { active.activeWalletId == walletId }
    }

    override fun signPayload(payload: String): SignedWalletRequest {
        val id = active.activeWalletId
        if (id <= 0) throw WalletRequestAuthorizationRejected("No active wallet")

        // OkHttp вызывает перехватчик синхронно. Ждём Room только на потоке запроса.
        val signing = scope.future {
            val row = checkNotNull(root.first { it?.walletId == id })
            check(!lock.requiresUnlock() && active.activeWalletId == id)

            val key = keys.resolve(row.toLocal())
            val signature = try {
                EcdsaSigner.sign(payload.encodeToByteArray(), ByteUtils.toHex(key)).toHex()
            } finally {
                key.fill(0)
            }

            check(!lock.requiresUnlock() && active.activeWalletId == id && root.value == row)

            SignedWalletRequest(row.address, row.publicKey, signature)
        }

        return try {
            signing.get(5, TimeUnit.SECONDS)
        } catch (error: Exception) {
            signing.cancel(true)
            if (error is InterruptedException) Thread.currentThread().interrupt()

            throw WalletRequestAuthorizationRejected("Wallet signature unavailable", error)
        }
    }
}
