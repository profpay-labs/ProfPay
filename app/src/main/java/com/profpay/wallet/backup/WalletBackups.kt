package com.profpay.wallet.backup

import android.content.Context
import android.net.Uri
import com.profpay.core.common.WalletSpace
import com.profpay.core.crypto.WalletFile
import com.profpay.core.database.AppDatabase
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.CryptoManager
import com.profpay.data.user.dto.BackupCommand
import com.profpay.data.user.dto.BackupHistory
import com.profpay.data.user.repository.WalletDevicesRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.wallet.initializer.RestoreLocalProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import androidx.core.net.toUri

internal const val AUTO_BACKUP_ALIAS = "profpay.drive.versions.v1"

internal class SealedBackup(
    val bytes: ByteArray,
    val registration: BackupCommand,
    val owner: Long,
    val revision: String,
    val protectedKey: String?,
)

@Serializable
internal data class DriveVersion(val uri: String, val digest: String, val backupId: String)

@Serializable
internal data class PendingDriveVersion(val registration: BackupCommand, val revision: String, val digest: String)

@Serializable
internal data class DriveSchedule(
    val owner: Long,
    val roots: Set<String>,
    val reserve: String?,
    val revision: String,
    val protectedKey: String,
    val versions: List<DriveVersion>,
    val pending: PendingDriveVersion? = null,
) {
    fun resolve(actualDigest: String): DriveSchedule {
        val update = checkNotNull(pending)
        val oldest = versions.first()
        if (actualDigest == oldest.digest) return copy(pending = null)

        check(actualDigest == update.digest)
        val replacement = DriveVersion(oldest.uri, actualDigest, checkNotNull(update.registration.id))

        return copy(versions = versions.drop(1) + replacement, revision = update.revision, pending = null)
    }
}

@Singleton
internal class WalletBackups @Inject constructor(
    @ApplicationContext context: Context,
    private val db: AppDatabase,
    private val store: WalletBackupStore,
    private val profile: ProfileLocalRepository,
    private val devices: WalletDevicesRepository,
    private val enrollment: RestoreLocalProfile,
    private val documents: BackupDocuments,
    private val crypto: CryptoManager,
) {
    private val prefs = context.getSharedPreferences(WalletSpace.current.storageName("wallet_copies"), Context.MODE_PRIVATE)
    private val writes = Mutex()

    val enabled: Boolean get() = prefs.contains("schedule") && crypto.hasKey(AUTO_BACKUP_ALIAS)
    val paused: Boolean get() = prefs.getBoolean("paused", false)

    suspend fun history(): BackupHistory {
        store.requireAccess()

        return devices.backups(BackupCommand("LIST"))
    }

    suspend fun revoke(id: String): BackupHistory = writes.withLock {
        store.requireAccess()
        val result = devices.backups(BackupCommand("REVOKE", id))

        if (enabled && schedule().versions.any { it.backupId == id }) disableLocked()
        result
    }

    suspend fun prepare(
        selected: Set<String>,
        reserve: String?,
        password: CharArray,
        automatic: Boolean,
    ): SealedBackup {
        store.requireAccess()
        enrollment.synchronize(force = true)

        return store.snapshot(selected, reserve).use { archive ->
            WalletFile.derive(password).use { key ->
                val protected = if (automatic) key.wrap { material ->
                    val cipher = crypto.encrypt(AUTO_BACKUP_ALIAS, material)
                    Base64.getEncoder().encodeToString(cipher.iv + cipher.cipherText)
                } else null

                seal(archive, key, protected)
            }
        }
    }

    private fun seal(archive: WalletArchive, key: WalletFile, protected: String?): SealedBackup {
        val registration = BackupCommand(
            action = "REGISTER", id = archive.id, publicKey = WalletFile.publicKey(archive.signingSeed),
            roots = archive.entries.map { it.address }, reserve = archive.reserve?.address,
        )
        val items = archive.entries.map { it.item }

        return SealedBackup(archive.seal(key), registration, archive.owner, revision(items, registration.reserve), protected)
    }

    private fun revision(items: List<BackupItem>, reserve: String?): String {
        val text = items.sortedBy { it.address }.joinToString("|") {
            "${it.address}:${it.addressCount}:${it.name.length}:${it.name}"
        }

        return documents.fingerprint("$text/$reserve".encodeToByteArray())
    }

    suspend fun save(file: SealedBackup, targets: List<Uri>, requireDrive: Boolean): BackupHistory = writes.withLock {
        store.requireAccess()
        check(file.owner == profile.getUserId())
        val automatic = file.protectedKey != null
        require(targets.size == (if (automatic) 3 else 1) && targets.distinct().size == targets.size)
        if ((requireDrive || automatic) && targets.any { !documents.isDrive(it) }) throw WrongDrive()

        val retained = mutableListOf<Uri>()
        try {
            for (target in targets) {
                if (automatic) {
                    documents.remember(target)
                    retained.add(target)
                }
                documents.write(target, file.bytes)
            }

            store.requireAccess()
            val history = register(file.registration, documents.isDrive(targets.first()))

            if (automatic) {
                val digest = documents.fingerprint(file.bytes)
                val versions = targets.map { DriveVersion(it.toString(), digest, checkNotNull(file.registration.id)) }
                val schedule = DriveSchedule(
                    file.owner, checkNotNull(file.registration.roots).toSet(), file.registration.reserve,
                    file.revision, checkNotNull(file.protectedKey), versions,
                )
                saveSchedule(schedule)
                retained.clear()
            }

            history
        } finally {
            retained.forEach(documents::release)
        }
    }

    private suspend fun register(request: BackupCommand, drive: Boolean): BackupHistory {
        store.requireAccess()
        val command = BackupCommand(
            request.action, request.id, request.publicKey, request.roots, request.reserve,
            if (drive) "DRIVE" else "FILE",
        )
        // REGISTER идемпотентен для одного файла. При потере ответа не создаём вторую копию.
        val history = try {
            devices.backups(command)
        } catch (error: NetworkError) {
            if (error !is NetworkError.TimeoutError && error !is NetworkError.ConnectionError) throw error

            delay(1_000)
            store.requireAccess()
            devices.backups(command)
        }
        check(history.backups.any { it.id == command.id && !it.revoked })

        return history
    }

    suspend fun disable() = writes.withLock { disableLocked() }

    private fun disableLocked() {
        val uris = if (enabled) schedule().versions.map { it.uri.toUri() } else emptyList()
        crypto.deleteKey(AUTO_BACKUP_ALIAS)
        check(prefs.edit().clear().commit())
        uris.forEach(documents::release)
    }

    private fun saveSchedule(schedule: DriveSchedule) {
        val data = Json.encodeToString(schedule).encodeToByteArray()
        val cipher = crypto.encrypt(AUTO_BACKUP_ALIAS, data)
        val encoded = Base64.getEncoder().encodeToString(cipher.iv + cipher.cipherText)

        check(prefs.edit().putString("schedule", encoded).remove("paused").commit())
    }

    private fun unseal(encoded: String): ByteArray {
        val bytes = Base64.getDecoder().decode(encoded)
        return crypto.decrypt(AUTO_BACKUP_ALIAS, bytes.copyOf(12), bytes.copyOfRange(12, bytes.size))
    }

    private fun schedule(): DriveSchedule {
        val plain = unseal(checkNotNull(prefs.getString("schedule", null)))
        return Json.decodeFromString<DriveSchedule>(plain.decodeToString())
    }

    // Подписка существует только на разблокированном основном экране с сетью.
    suspend fun observe() = withContext(Dispatchers.IO) {
        if (WalletSpace.current != WalletSpace.Primary) return@withContext

        db.invalidationTracker.createFlow("wallet_profile", "addresses", "central_address").conflate().collect {
            if (!prefs.contains("schedule")) return@collect

            try {
                writes.withLock {
                    if (enabled) refresh(schedule())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                prefs.edit().putBoolean("paused", true).apply()
            }
        }
    }

    private suspend fun refresh(saved: DriveSchedule) {
        store.requireAccess()
        check(profile.getUserId() == saved.owner)

        val plan = if (saved.pending == null) {
            saved
        } else {
            val uri = saved.versions.first().uri.toUri()
            check(documents.isDrive(uri))
            val digest = documents.fingerprint(documents.read(uri))

            finishUpdate(saved, digest)
        }

        val inventory = store.inventory()
        val selected = inventory.wallets.filter { it.address in plan.roots }
        check(selected.size == plan.roots.size && (plan.reserve == null || plan.reserve == inventory.reserve))
        if (revision(selected, plan.reserve) == plan.revision) {
            if (paused) prefs.edit().remove("paused").apply()
            return
        }

        val active = history().backups.filterNot { it.revoked }.map { it.id }
        check(plan.versions.all { it.backupId in active })

        val oldest = plan.versions.first()
        val target = oldest.uri.toUri()
        check(documents.isDrive(target))

        val material = unseal(plan.protectedKey)
        val key = try {
            WalletFile.unwrap(material)
        } finally {
            material.fill(0)
        }

        val file = key.use {
            store.snapshot(plan.roots, plan.reserve).use { archive -> seal(archive, it, null) }
        }

        // После обрыва между записью и регистрацией можно безопасно повторить тот же запрос.
        val update = PendingDriveVersion(file.registration, file.revision, documents.fingerprint(file.bytes))
        val pending = plan.copy(pending = update)
        store.requireAccess()
        saveSchedule(pending)

        documents.write(target, file.bytes, oldest.digest)
        finishUpdate(pending, update.digest)
    }

    private suspend fun finishUpdate(plan: DriveSchedule, digest: String): DriveSchedule {
        val next = plan.resolve(digest)
        val update = checkNotNull(plan.pending)
        val previousId = plan.versions.first().backupId
        if (digest == update.digest) {
            register(update.registration, drive = true)
            if (next.versions.none { it.backupId == previousId }) {
                devices.backups(BackupCommand("REVOKE", previousId))
            }
        }

        store.requireAccess()
        saveSchedule(next)

        return next
    }
}
