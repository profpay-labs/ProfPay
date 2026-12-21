package com.profpay.wallet.initializer

import android.content.SharedPreferences
import android.util.Log
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.security.InstallationSecret
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.AppLockManager.UnlockedSession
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    private val installationSecret: InstallationSecret,
    private val mergeAttempts: ProfileMergeAttempts,
) : WalletEnrollment {
    private val mutex = Mutex()
    private var checkedAppId: String? = null
    private var checkedReserve: String? = null

    suspend fun synchronize(
        session: UnlockedSession? = lockManager.unlockedSession.value,
        recoveryCode: String? = null,
        force: Boolean = false,
    ) = withContext(io) {
        mutex.withLock {
            if (session == null) return@withLock
            ensureSession(session)

            val roots = addresses.getAllGeneralAddresses().sortedBy { it.walletId }
            if (roots.isEmpty()) return@withLock

            val appId = initializer.installationId()
            val reserve = centralAddresses.get()?.address
            if (!force && checkedAppId == appId && checkedReserve == reserve && profiles.exists()) return@withLock

            for (root in roots) {
                ensureSession(session)
                storage.repairIncompleteWallet(root.walletId)
            }

            val registered = state.getAppState() as? AppState.Registered
            val verified = verify(
                appId,
                roots,
                pending = null,
                expectedOwner = registered?.userId,
                recoveryCode = recoveryCode,
                session = session,
            )

            ensureSession(session)
            profiles.create(verified)
            checkedAppId = verified.appId
            checkedReserve = reserve
        }
    }

    override suspend fun enroll(data: WalletAddressesData, importing: Boolean, owner: Long?): UserProfile =
        enroll(data, importing, owner, recoveryCode = null)

    override suspend fun recover(data: WalletAddressesData, owner: Long?, recoveryCode: String): UserProfile =
        enroll(data, importing = true, owner, recoveryCode)

    override suspend fun merge(data: WalletAddressesData, mergeToken: String, recoveryCode: String?): UserProfile =
        enroll(data, importing = true, owner = null, recoveryCode = recoveryCode, mergeToken = mergeToken)

    override fun completeMerge(attemptId: String) = mergeAttempts.complete(attemptId)

    private suspend fun enroll(
        data: WalletAddressesData,
        importing: Boolean,
        owner: Long?,
        recoveryCode: String?,
        mergeToken: String? = null,
    ): UserProfile = withContext(io) {
        mutex.withLock {
            check(!lockManager.requiresUnlock())

            val current = state.getAppState()
            check(current != AppState.NeedsProfileRestore)
            val registered = current as? AppState.Registered

            val roots = addresses.getAllGeneralAddresses().sortedBy { it.walletId }
            if (mergeToken != null) check(registered != null && roots.isNotEmpty() && importing)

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
            verify(
                initializer.installationId(), roots.take(1), data, registered?.userId ?: owner,
                recoveryCode = recoveryCode, mergeToken = mergeToken,
            )
        }
    }

    private suspend fun verify(
        appId: String,
        roots: List<WalletAddressLocal>,
        pending: WalletAddressesData?,
        expectedOwner: Long?,
        recoveryCode: String? = null,
        mergeToken: String? = null,
        session: UnlockedSession? = null,
    ): UserProfile {
        val token = initializer.deviceToken() ?: throw DeviceUnavailable()
        val local = mutableMapOf<String, WalletAddressLocal>()

        suspend fun ensureKeyAccess() {
            if (session != null) ensureSession(session) else check(!lockManager.requiresUnlock())
        }

        suspend fun proof(row: WalletAddressLocal): AddressForRestore {
            ensureKeyAccess()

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

        if (session != null) ensureSession(session)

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
            installationSecret = installationSecret.getOrCreate(),
            recoveryCode = recoveryCode,
            mergeToken = mergeToken,
        )

        if (session != null) ensureSession(session)

        return remote.restore(mergeAttempts.attach(profile)) { address, message ->
            ensureKeyAccess()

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

    private suspend fun ensureSession(session: UnlockedSession) {
        currentCoroutineContext().ensureActive()
        if (lockManager.unlockedSession.value !== session) {
            throw CancellationException("Profile recovery session ended")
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
