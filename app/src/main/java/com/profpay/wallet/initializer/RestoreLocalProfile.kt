package com.profpay.wallet.initializer

import android.content.SharedPreferences
import android.util.Log
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.AddressForRestore
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.SotForRestore
import com.profpay.domain.user.repository.WalletForRestore
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.PrefKeys
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class RestoreLocalProfile @Inject constructor(
    private val initializer: AppInitializer,
    private val state: AppStateRepository,
    private val storage: WalletCreationRepository,
    private val profiles: ProfileLocalRepository,
    private val addresses: AddressLocalRepository,
    private val centralAddresses: CentralAddressLocalRepository,
    private val privateKeys: PrivateKeyProvider,
    private val remote: ProfileRestoreRepository,
    private val tron: TronAddressApi,
    private val lockManager: AppLockManager,
    private val prefs: SharedPreferences,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : WalletEnrollment {
    private val mutex = Mutex()
    private var checkedAppId: String? = null

    suspend operator fun invoke() = withContext(io) {
        mutex.withLock {
            if (lockManager.requiresUnlock()) return@withLock

            val roots = addresses.getAllGeneralAddresses().sortedBy { it.walletId }
            if (roots.isEmpty()) return@withLock

            val appId = initializer.installationId()
            if (checkedAppId == appId && profiles.exists()) return@withLock

            for (root in roots) storage.repairIncompleteWallet(root.walletId)

            val verified = verify(appId, roots, pending = null, expectedOwner = null)
            profiles.create(verified)
            checkedAppId = verified.appId
        }
    }

    override suspend fun enroll(data: WalletAddressesData, importing: Boolean, owner: Long?): UserProfile = withContext(io) {
        mutex.withLock {
            check(!lockManager.requiresUnlock())

            val current = state.getAppState()
            check(current != AppState.NeedsProfileRestore)
            val registered = current as? AppState.Registered
            if (registered != null && owner != null) check(registered.userId == owner)

            val roots = addresses.getAllGeneralAddresses().sortedBy { it.walletId }
            if (registered == null && !importing && !centralAddresses.exists()) {
                val reserve = tron.generateSingleAddress()
                centralAddresses.insert(
                    CentralAddressLocal(
                        address = reserve.address,
                        publicKey = reserve.publicKey,
                        privateKey = reserve.privateKey,
                    ),
                )
            }

            // При добавлении нового кошелька доказываем владение и прежним корнем.
            verify(initializer.installationId(), roots.take(1), data, registered?.userId ?: owner)
        }
    }

    private suspend fun verify(
        appId: String,
        roots: List<WalletAddressLocal>,
        pending: WalletAddressesData?,
        expectedOwner: Long?,
    ): UserProfile {
        val token = initializer.deviceToken() ?: throw DeviceUnavailable()
        val local = mutableMapOf<String, WalletAddressLocal>()

        suspend fun proof(row: WalletAddressLocal): AddressForRestore {
            check(!lockManager.requiresUnlock())

            val address = prepareAddress(row.address, privateKeys.resolve(row), "wallet")
            check(local.putIfAbsent(address.address, row) == null)

            return address
        }

        val wallets = roots.map { root ->
            val general = proof(root)
            val sots = if (pending == null) {
                addresses.getSotsWithTokensByBlockchain(root.blockchainName, root.walletId)
                    .map { it.address }
                    .filterNot { it.isGeneralAddress }
                    .map { row ->
                        val sot = proof(row)
                        SotForRestore(sot.address, sot.pubKey, row.sotIndex.toInt(), row.sotDerivationIndex)
                    }
            } else {
                emptyList()
            }

            WalletForRestore(general, sots)
        }.toMutableList()

        val incoming = pending?.addresses.orEmpty().associateBy { it.address }
        if (pending != null) {
            check(incoming.size == pending.addresses.size && incoming.keys.none { it in local })
            val root = incoming.values.single { it.derivationIndex == 0 }
            val sots = incoming.values.filterNot { it === root }.map {
                SotForRestore(it.address, it.publicKey, it.sotIndex.toInt(), it.derivationIndex)
            }

            wallets.add(WalletForRestore(AddressForRestore(root.address, root.publicKey), sots))
        }

        val central = centralAddresses.get()
        val reserve = central?.let { prepareAddress(it.address, ByteUtils.parseHex(it.privateKey), "central") }
        val profile = LocalProfileForRestore(
            appId = appId,
            deviceToken = token,
            wallets = wallets,
            central = reserve,
            enrollment = pending != null,
            consentAccepted = prefs.getBoolean(PrefKeys.ACCEPTED_RULES, false),
            expectedUserId = expectedOwner,
        )

        return remote.restore(profile) { address, message ->
            check(!lockManager.requiresUnlock())

            val key = when {
                central != null && address == reserve?.address -> central.privateKey
                address in local -> privateKeys.resolveHex(local.getValue(address))
                else -> tron.deriveHexPrivateKeyFromEntropy(
                    checkNotNull(pending).entropy,
                    incoming.getValue(address).derivationIndex,
                )
            }

            EcdsaSigner.sign(message, key).toHex()
        }
    }

    private fun prepareAddress(storedAddress: String, privateKey: ByteArray, kind: String): AddressForRestore {
        val publicKey = try {
            EcdsaSigner.derivePublicKey(privateKey)
        } finally {
            privateKey.fill(0)
        }

        val derivedAddress = checkNotNull(tron.publicKeyToAddress(publicKey))

        val savedAddress = storedAddress.trim()
        val hexAddress = if (savedAddress.startsWith("0x", ignoreCase = true)) savedAddress.drop(2) else savedAddress

        val matches = savedAddress == derivedAddress ||
            (TRON_HEX_ADDRESS.matches(hexAddress) && tron.hexToBase58CheckAddress(hexAddress) == derivedAddress)

        if (!matches) {
            Log.w("ProfileRestore", "Saved $kind address does not match its signing key")
            error("Address ownership check failed")
        }
        return AddressForRestore(derivedAddress, ByteUtils.toHex(publicKey))
    }

    private companion object {
        val TRON_HEX_ADDRESS = Regex("41[0-9a-fA-F]{40}")
    }
}

class DeviceUnavailable : Exception()
