package com.profpay.domain.wallet.usecase

import com.profpay.domain.user.exception.DeviceUnavailable
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.AddressForRestore
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.InstallationEnrollment
import com.profpay.domain.user.repository.ProfileMergeJournal
import com.profpay.domain.user.repository.UserAgreement
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.SotForRestore
import com.profpay.domain.user.repository.WalletForRestore
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RestoreLocalProfile(
    private val installation: InstallationEnrollment,
    private val state: AppStateRepository,
    private val storage: WalletCreationRepository,
    private val profiles: ProfileLocalRepository,
    private val addresses: AddressLocalRepository,
    private val centralAddresses: CentralAddressLocalRepository,
    private val remote: ProfileRestoreRepository,
    private val ownership: ProfileOwnership,
    private val requireUnlocked: suspend () -> Unit,
    private val agreement: UserAgreement,
    private val io: CoroutineDispatcher,
    private val mergeAttempts: ProfileMergeJournal,
) : WalletEnrollment {
    private val mutex = Mutex()
    private var checkedAppId: String? = null
    private var checkedReserve: String? = null

    suspend fun synchronize(
        requireAccess: () -> Unit,
        recoveryCode: String? = null,
        force: Boolean = false,
    ) = withContext(io) {
        mutex.withLock {
            ensureSession(requireAccess)

            val roots = addresses.getAllGeneralAddresses().sortedBy { it.walletId }
            if (roots.isEmpty()) return@withLock

            val appId = installation.installationId()
            val reserve = centralAddresses.get()?.address
            if (!force && checkedAppId == appId && checkedReserve == reserve && profiles.exists()) return@withLock

            for (root in roots) {
                ensureSession(requireAccess)
                storage.repairIncompleteWallet(root.walletId)
            }

            val registered = state.getAppState() as? AppState.Registered
            val verified = verify(
                appId,
                roots,
                pending = null,
                expectedOwner = registered?.userId,
                recoveryCode = recoveryCode,
                requireAccess = requireAccess,
            )

            ensureSession(requireAccess)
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
            requireUnlocked()

            val current = state.getAppState()
            check(current != AppState.NeedsProfileRestore)
            val registered = current as? AppState.Registered

            val roots = addresses.getAllGeneralAddresses().sortedBy { it.walletId }
            if (mergeToken != null) check(registered != null && roots.isNotEmpty() && importing)

            if (registered == null && !importing && !centralAddresses.exists()) {
                centralAddresses.insert(ownership.generateReserve())
            }

            // При добавлении нового кошелька доказываем владение и прежним корнем.
            verify(
                installation.installationId(), roots.take(1), data, registered?.userId ?: owner,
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
        requireAccess: (() -> Unit)? = null,
    ): UserProfile {
        val token = installation.deviceToken() ?: throw DeviceUnavailable()
        val local = mutableMapOf<String, WalletAddressLocal>()

        suspend fun ensureKeyAccess() {
            if (requireAccess != null) ensureSession(requireAccess) else requireUnlocked()
        }

        suspend fun proof(row: WalletAddressLocal): AddressForRestore {
            ensureKeyAccess()

            val address = ownership.walletAddress(row)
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

        if (requireAccess != null) ensureSession(requireAccess)

        val central = centralAddresses.get()
        val reserve = central?.let(ownership::reserveAddress)
        val profile = LocalProfileForRestore(
            appId = appId,
            deviceToken = token,
            wallets = wallets,
            central = reserve,
            enrollment = pending != null,
            consentAccepted = agreement.isAccepted(),
            expectedUserId = expectedOwner,
            installationSecret = installation.installationSecret(),
            recoveryCode = recoveryCode,
            mergeToken = mergeToken,
        )

        if (requireAccess != null) ensureSession(requireAccess)

        return remote.restore(mergeAttempts.attach(profile)) { address, message ->
            ensureKeyAccess()

            when {
                central != null && address == reserve?.address -> ownership.signReserve(central, message)
                address in local -> ownership.signWallet(local.getValue(address), message)
                else -> ownership.signIncoming(
                    checkNotNull(pending).entropy,
                    incoming.getValue(address).derivationIndex,
                    message,
                )
            }
        }
    }

    private suspend fun ensureSession(requireAccess: () -> Unit) {
        currentCoroutineContext().ensureActive()
        requireAccess()
    }
}
