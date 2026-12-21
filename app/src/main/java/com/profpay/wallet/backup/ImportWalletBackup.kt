package com.profpay.wallet.backup

import android.content.SharedPreferences
import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.crypto.WalletFile
import com.profpay.core.security.InstallationSecret
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AddressForRestore
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.BackupProof
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.SotForRestore
import com.profpay.domain.user.repository.WalletForRestore
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.initializer.AppInitializer
import com.profpay.wallet.initializer.ProfileMergeAttempts
import com.profpay.wallet.initializer.DeviceUnavailable
import com.profpay.wallet.security.WalletSession
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
internal class ImportWalletBackup @Inject constructor(
    private val store: WalletBackupStore,
    private val state: AppStateRepository,
    private val initializer: AppInitializer,
    private val credentials: InstallationSecret,
    private val prefs: SharedPreferences,
    private val addresses: AddressLocalRepository,
    private val privateKeys: PrivateKeyProvider,
    private val tron: TronAddressApi,
    private val remote: ProfileRestoreRepository,
    private val wallets: WalletRepository,
    private val mergeAttempts: ProfileMergeAttempts,
) {
    private val imports = Mutex()

    suspend fun restore(
        archive: WalletArchive,
        selected: Set<String>,
        includeReserve: Boolean,
        consent: String?,
        access: WalletSession,
    ): Long = imports.withLock {
        store.requireAccess(access)
        val current = state.getAppState()
        check(current != AppState.NeedsProfileRestore)
        val owner = (current as? AppState.Registered)?.userId ?: archive.owner
        val anchor = if (owner != archive.owner) {
            checkNotNull(addresses.getAllGeneralAddresses().minByOrNull { it.walletId })
        } else {
            null
        }
        check(consent == null || anchor != null)

        val entries = archive.entries.filter { it.address in selected }
        require(entries.isNotEmpty() && entries.size == selected.size)
        val reserve = if (includeReserve) store.systemAddress(requireNotNull(archive.reserve)) else null
        val anchorCount = if (anchor == null) 0 else 1
        require(entries.size + anchorCount <= 100)
        var addressCount = anchorCount + if (reserve == null) 0 else 1

        val incoming = entries.map { entry ->
            store.requireAccess(access)
            val latest = wallets.getWalletData(entry.address).getOrThrow().derivedIndices.filterNot { it == 0 }

            // Ограничиваем объём работы до вывода ключей, в том числе для устаревшей копии.
            addressCount += 1 + (latest.maxOrNull() ?: 0)
            require(addressCount in 1..1000)

            store.requireAccess(access)
            store.prepare(entry, latest)
        }

        store.validateLocal(incoming, reserve)

        store.requireAccess(access)
        val request = LocalProfileForRestore(
            appId = initializer.installationId(),
            deviceToken = initializer.deviceToken() ?: throw DeviceUnavailable(),
            wallets = proofs(incoming, anchor),
            central = reserve?.let { AddressForRestore(it.address, it.publicKey) },
            enrollment = true,
            consentAccepted = prefs.getBoolean(PrefKeys.ACCEPTED_RULES, false),
            expectedUserId = owner,
            installationSecret = credentials.getOrCreate(),
            mergeToken = consent,
            backup = BackupProof(archive.id) { WalletFile.sign(archive.signingSeed, it) },
        )

        val signers = incoming.flatMap { wallet ->
            wallet.data.addresses.map { it.address to (wallet.entry to it.derivationIndex) }
        }.toMap()
        store.requireAccess(access)
        val verified = remote.restore(mergeAttempts.attach(request)) { address, message ->
            store.requireAccess(access)
            val key = when (address) {
                anchor?.address -> privateKeys.resolveHex(checkNotNull(anchor))
                reserve?.address -> checkNotNull(reserve).privateKey
                else -> {
                    val (entry, index) = signers.getValue(address)
                    tron.deriveHexPrivateKeyFromEntropy(entry.entropy, index)
                }
            }

            EcdsaSigner.sign(message, key).toHex()
        }

        store.requireAccess(access)
        check(verified.userId == owner && verified.appId == request.appId)

        val id = store.commit(incoming, reserve, verified, access)
        verified.mergeAttemptId?.let(mergeAttempts::complete)
        id
    }

    private fun proofs(incoming: List<PreparedWallet>, anchor: WalletAddressLocal?): List<WalletForRestore> = buildList {
        if (anchor != null) {
            add(WalletForRestore(AddressForRestore(anchor.address, anchor.publicKey), emptyList()))
        }

        for (wallet in incoming) {
            val root = wallet.data.addresses.first()
            val cells = wallet.data.addresses.drop(1).map {
                SotForRestore(it.address, it.publicKey, it.sotIndex.toInt(), it.derivationIndex)
            }

            add(WalletForRestore(AddressForRestore(root.address, root.publicKey), cells))
        }
    }
}
