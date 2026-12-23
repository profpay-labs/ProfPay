package com.profpay.data.backup

import com.profpay.core.crypto.WalletFile
import com.profpay.core.security.lock.WalletSession
import com.profpay.domain.backup.BackupImportSession
import com.profpay.domain.backup.RestoreWalletBackup
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportWalletBackup @Inject constructor(
    private val store: WalletBackupStore,
    private val restore: RestoreWalletBackup,
) {
    suspend fun restore(
        archive: WalletArchive,
        selected: Set<String>,
        includeReserve: Boolean,
        consent: String?,
        access: WalletSession,
    ): Long = restore.restore(ImportSession(archive, access), selected, includeReserve, consent)

    private inner class ImportSession(
        private val archive: WalletArchive,
        private val access: WalletSession,
    ) : BackupImportSession {
        private val prepared = mutableListOf<PreparedWallet>()

        override val id get() = archive.id
        override val owner get() = archive.owner
        override val walletAddresses get() = archive.entries.map { it.address }

        override suspend fun requireAccess() = store.requireAccess(access)

        override fun reserve(): CentralAddressLocal = store.systemAddress(requireNotNull(archive.reserve))

        override fun signBackup(message: ByteArray): String = WalletFile.sign(archive.signingSeed, message)

        override suspend fun prepare(address: String, indices: List<Int>): WalletAddressesData {
            val entry = archive.entries.single { it.address == address }
            val wallet = store.prepare(entry, indices)
            prepared.add(wallet)

            return wallet.data
        }

        override suspend fun validate(reserve: CentralAddressLocal?) = store.validateLocal(prepared, reserve)

        override suspend fun commit(reserve: CentralAddressLocal?, verified: UserProfile): Long =
            store.commit(prepared, reserve, verified, access)
    }
}
