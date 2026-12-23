package com.profpay.domain.backup

import com.profpay.domain.user.exception.DeviceUnavailable
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AddressForRestore
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.BackupProof
import com.profpay.domain.user.repository.InstallationEnrollment
import com.profpay.domain.user.repository.ProfileMergeJournal
import com.profpay.domain.user.repository.UserAgreement
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.SotForRestore
import com.profpay.domain.user.repository.WalletForRestore
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.usecase.ProfileOwnership
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import javax.inject.Inject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RestoreWalletBackup @Inject constructor(
    private val state: AppStateRepository,
    private val installation: InstallationEnrollment,
    private val agreement: UserAgreement,
    private val addresses: AddressLocalRepository,
    private val ownership: ProfileOwnership,
    private val remote: ProfileRestoreRepository,
    private val wallets: WalletRepository,
    private val mergeAttempts: ProfileMergeJournal,
) {
    private val imports = Mutex()

    suspend fun restore(
        archive: BackupImportSession,
        selected: Set<String>,
        includeReserve: Boolean,
        consent: String?,
    ): Long = imports.withLock {
        archive.requireAccess()
        val current = state.getAppState()
        check(current != AppState.NeedsProfileRestore)

        val owner = (current as? AppState.Registered)?.userId ?: archive.owner
        val anchor = if (owner != archive.owner) {
            checkNotNull(addresses.getAllGeneralAddresses().minByOrNull { it.walletId })
        } else {
            null
        }
        check(consent == null || anchor != null)

        val entries = archive.walletAddresses.filter { it in selected }
        require(entries.isNotEmpty() && entries.size == selected.size)
        val reserve = if (includeReserve) archive.reserve() else null
        val anchorCount = if (anchor == null) 0 else 1
        require(entries.size + anchorCount <= 100)
        var addressCount = anchorCount + if (reserve == null) 0 else 1

        val incoming = entries.map { address ->
            archive.requireAccess()
            val latest = wallets.getWalletData(address).getOrThrow().derivedIndices.filterNot { it == 0 }

            // Ограничиваем объём работы до вывода ключей, в том числе для устаревшей копии.
            addressCount += 1 + (latest.maxOrNull() ?: 0)
            require(addressCount in 1..1000)

            archive.requireAccess()
            archive.prepare(address, latest)
        }

        archive.validate(reserve)

        archive.requireAccess()
        val request = LocalProfileForRestore(
            appId = installation.installationId(),
            deviceToken = installation.deviceToken() ?: throw DeviceUnavailable(),
            wallets = proofs(incoming, anchor),
            central = reserve?.let { AddressForRestore(it.address, it.publicKey) },
            enrollment = true,
            consentAccepted = agreement.isAccepted(),
            expectedUserId = owner,
            installationSecret = installation.installationSecret(),
            mergeToken = consent,
            backup = BackupProof(archive.id, archive::signBackup),
        )

        val signers = incoming.flatMap { wallet ->
            wallet.addresses.map { it.address to (wallet to it.derivationIndex) }
        }.toMap()

        archive.requireAccess()
        val verified = remote.restore(mergeAttempts.attach(request)) { address, message ->
            archive.requireAccess()
            when (address) {
                anchor?.address -> ownership.signWallet(checkNotNull(anchor), message)
                reserve?.address -> ownership.signReserve(checkNotNull(reserve), message)
                else -> {
                    val (wallet, index) = signers.getValue(address)
                    ownership.signIncoming(wallet.entropy, index, message)
                }
            }
        }

        archive.requireAccess()
        check(verified.userId == owner && verified.appId == request.appId)

        val id = archive.commit(reserve, verified)
        verified.mergeAttemptId?.let(mergeAttempts::complete)

        id
    }

    private fun proofs(incoming: List<WalletAddressesData>, anchor: WalletAddressLocal?): List<WalletForRestore> = buildList {
        if (anchor != null) {
            add(WalletForRestore(AddressForRestore(anchor.address, anchor.publicKey), emptyList()))
        }

        for (wallet in incoming) {
            val root = wallet.addresses.first()
            val cells = wallet.addresses.drop(1).map {
                SotForRestore(it.address, it.publicKey, it.sotIndex.toInt(), it.derivationIndex)
            }

            add(WalletForRestore(AddressForRestore(root.address, root.publicKey), cells))
        }
    }
}
