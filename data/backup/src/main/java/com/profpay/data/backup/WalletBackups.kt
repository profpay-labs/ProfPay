package com.profpay.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.common.ext.editAndCommit
import com.profpay.core.crypto.WalletFile
import com.profpay.core.database.AppDatabase
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.backup.AUTO_BACKUP_ALIAS
import com.profpay.core.security.backup.ActiveWalletBackupSync
import com.profpay.core.security.backup.WalletBackupOperations.PreparedBackup
import com.profpay.data.backup.document.BackupDocuments
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.exception.DriveBackupDestinationUnavailable
import com.profpay.domain.wallet.exception.WrongDrive
import com.profpay.domain.wallet.model.BackupItem
import com.profpay.domain.wallet.model.BackupSaveStatus
import com.profpay.core.security.profile.ProfileSynchronization
import com.profpay.core.security.lock.WalletSession
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal class SealedBackup(
    val bytes: ByteArray,
    val registration: BackupRegistrationRecord,
    val owner: Long,
    val revision: String,
    val protectedKey: String?,
) : PreparedBackup {
    override val id: String get() = registration.id
}

// Поля совпадают с журналом предыдущих версий, где сохранялась команда API.
@Serializable
internal data class BackupRegistrationRecord(
    val action: String,
    val id: String,
    val publicKey: String,
    val roots: List<String>,
    val reserve: String? = null,
    val storage: String? = null,
)

@Serializable
internal data class DriveVersion(val uri: String, val digest: String, val backupId: String)

@Serializable
internal data class PendingDriveVersion(
    val registration: BackupRegistrationRecord,
    val revision: String,
    val digest: String,
    val encryptedFile: String? = null,
)

@Serializable
internal data class PendingBackupRegistration(
    val owner: Long,
    val command: BackupRegistrationRecord,
    val drive: Boolean,
    val schedule: DriveSchedule?,
    val driveWrite: PendingDriveWrite? = null,
) {
    val destinations: List<String>
        get() = driveWrite?.destinations ?: schedule?.versions.orEmpty().map { it.uri }
}

@Serializable
internal data class PendingDriveWrite(val destinations: List<String>, val encryptedFile: String)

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
        val replacement = DriveVersion(oldest.uri, actualDigest, update.registration.id)

        return copy(versions = versions.drop(1) + replacement, revision = update.revision, pending = null)
    }
}

@Singleton
internal class WalletBackups @Inject constructor(
    @ApplicationContext context: Context,
    private val db: AppDatabase,
    private val store: WalletBackupStore,
    private val profile: ProfileLocalRepository,
    private val devices: ProfileProtectionRepository,
    private val enrollment: ProfileSynchronization,
    private val documents: BackupDocuments,
    private val crypto: CryptoManager,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ActiveWalletBackupSync {
    private val prefs = context.getSharedPreferences(WalletSpace.current.storageName("wallet_copies"), Context.MODE_PRIVATE)
    private val writes = Mutex()
    private val registrations = MutableStateFlow(0L)

    val enabled: Boolean get() = prefs.contains("schedule") && crypto.hasKey(AUTO_BACKUP_ALIAS)
    private val paused: Boolean get() = prefs.getBoolean("paused", false)

    suspend fun history(): BackupHistory {
        store.requireAccess()
        val history = devices.listBackups()
        store.requireAccess()

        return history
    }

    suspend fun saveStatus(): BackupSaveStatus {
        store.requireAccess()

        val pending = prefs.contains(registrationKey(profile.getUserId())) && crypto.hasKey(AUTO_BACKUP_ALIAS)

        return BackupSaveStatus(enabled, paused, pending)
    }

    suspend fun revoke(id: String): BackupHistory = writes.withLock {
        store.requireAccess()
        val result = devices.revokeBackup(id)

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
        val registration = BackupRegistrationRecord(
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
        requireOwner(file.owner)
        finishRegistration()

        val automatic = file.protectedKey != null
        require(targets.size == (if (automatic) 3 else 1) && targets.distinct().size == targets.size)
        val drive = documents.isDrive(targets.first())
        if ((requireDrive || automatic) && (!drive || targets.drop(1).any { !documents.isDrive(it) })) throw WrongDrive()

        if (drive) {
            journalDriveSave(file, targets)
        } else {
            documents.write(targets.single(), file.bytes)
            requireOwner(file.owner)
            saveRegistration(PendingBackupRegistration(file.owner, file.registration, drive = false, schedule = null))
        }

        checkNotNull(finishRegistration())
    }

    private suspend fun journalDriveSave(file: SealedBackup, targets: List<Uri>) {
        val destinations = targets.map(Uri::toString)
        val schedule = file.protectedKey?.let { protectedKey ->
            val digest = documents.fingerprint(file.bytes)
            val versions = destinations.map { DriveVersion(it, digest, file.registration.id) }

            DriveSchedule(
                file.owner, file.registration.roots.toSet(), file.registration.reserve,
                file.revision, protectedKey, versions,
            )
        }
        val write = PendingDriveWrite(destinations, Base64.getEncoder().encodeToString(file.bytes))
        val pending = PendingBackupRegistration(file.owner, file.registration, drive = true, schedule = schedule, driveWrite = write)
        val newGrants = targets.filterNot(documents::hasAccess)

        try {
            newGrants.forEach(documents::remember)
            requireOwner(file.owner)

            // Доступ к файлам и тот же зашифрованный архив должны пережить первую запись.
            saveRegistration(pending)
        } catch (failure: Throwable) {
            newGrants.forEach(documents::release)
            throw failure
        }
    }

    private suspend fun writeDriveCopies(owner: Long, write: PendingDriveWrite, access: WalletSession?) {
        val bytes = Base64.getDecoder().decode(write.encryptedFile)

        for (destination in write.destinations) {
            requireOwner(owner, access)

            val uri = destination.toUri()
            try {
                if (!documents.isDrive(uri) || !documents.hasAccess(uri)) throw DriveBackupDestinationUnavailable()

                val current = documents.read(uri)
                if (current.contentEquals(bytes)) continue

                // После прерывания записи может остаться только начало этой же копии.
                if (current.size >= bytes.size || current.indices.any { current[it] != bytes[it] }) {
                    throw DriveBackupDestinationUnavailable()
                }

                requireOwner(owner, access)
                documents.write(uri, bytes, previous = documents.fingerprint(current))
            } catch (error: SecurityException) {
                throw DriveBackupDestinationUnavailable(error)
            }
        }
    }

    private suspend fun finishRegistration(access: WalletSession? = null): BackupHistory? {
        store.requireAccess(access)
        val owner = profile.getUserId()
        val key = registrationKey(owner)
        val pending = readRegistration(key) ?: return null
        check(pending.owner == owner)
        val initial = pending.schedule
        val current = if (pending.destinations.isNotEmpty() && enabled) schedule() else null

        val history = try {
            pending.driveWrite?.let { writeDriveCopies(owner, it, access) }
            register(owner, pending.command, pending.drive, access)
        } catch (error: DriveBackupDestinationUnavailable) {
            requireOwner(owner, access)
            discardRegistration(pending, current)
            throw error
        } catch (error: ApiException) {
            if (error.errorCode == "BACKUP_CONFLICT") {
                requireOwner(owner, access)
                discardRegistration(pending, current)
            }

            throw error
        }
        requireOwner(owner, access)

        val complete = initial?.versions?.all { version ->
            documents.fingerprint(documents.read(version.uri.toUri())) == version.digest
        } == true

        check(prefs.editAndCommit {
            remove(key)

            if (complete) {
                putString("schedule", sealMetadata(Json.encodeToString(checkNotNull(initial))))
                remove("paused")
            }

            requireOwner(owner, access)
        })

        val replaced = if (complete) current?.versions.orEmpty().map { it.uri } else emptyList()
        releaseDestinations(pending.destinations + replaced, keep = if (complete) initial else current)

        return history
    }

    private fun discardRegistration(pending: PendingBackupRegistration, current: DriveSchedule?) {
        check(prefs.editAndCommit { remove(registrationKey(pending.owner)) })

        releaseDestinations(pending.destinations, keep = current)
    }

    private fun releaseDestinations(destinations: List<String>, keep: DriveSchedule?) {
        val retained = keep?.versions.orEmpty().map { it.uri }.toSet()
        destinations.distinct().filterNot { it in retained }.forEach { documents.release(it.toUri()) }
    }

    private suspend fun requireOwner(owner: Long, access: WalletSession? = null) {
        store.requireAccess(access)
        check(profile.getUserId() == owner)
        if (access != null) store.requireAccess(access)
    }

    private suspend fun register(
        owner: Long,
        request: BackupRegistrationRecord,
        drive: Boolean,
        access: WalletSession?,
    ): BackupHistory {
        requireOwner(owner, access)
        check(request.action == "REGISTER")
        val registration = BackupRegistration(
            id = request.id,
            publicKey = request.publicKey,
            roots = request.roots,
            reserve = request.reserve,
            drive = drive,
        )

        // REGISTER идемпотентен для одного файла. При потере ответа не создаём вторую копию.
        val history = try {
            devices.registerBackup(registration)
        } catch (error: NetworkError) {
            if (error !is NetworkError.TimeoutError && error !is NetworkError.ConnectionError) throw error

            delay(1_000.milliseconds)
            requireOwner(owner, access)
            devices.registerBackup(registration)
        }
        check(history.backups.any { it.id == registration.id && !it.revoked })

        return history
    }

    suspend fun disable() = writes.withLock { disableLocked() }

    private suspend fun disableLocked() {
        val activeTargets = if (enabled) schedule().versions else emptyList()
        val key = registrationKey(profile.getUserId())
        val pending = readRegistration(key)
        val uris = (activeTargets + pending?.schedule?.versions.orEmpty()).map { it.uri.toUri() }.distinct()
        val writing = pending?.driveWrite?.destinations.orEmpty().map { it.toUri() }.toSet()

        check(prefs.editAndCommit {
            remove("schedule")
            remove("paused")

            if (pending == null && !hasPendingRegistration()) {
                crypto.deleteKey(AUTO_BACKUP_ALIAS)
            } else if (pending != null) {
                putString(key, sealMetadata(Json.encodeToString(pending.copy(schedule = null))))
            }
        })

        uris.filterNot { it in writing }.forEach(documents::release)
    }

    private fun saveSchedule(schedule: DriveSchedule) {
        val encoded = sealMetadata(Json.encodeToString(schedule))

        check(prefs.editAndCommit {
            putString("schedule", encoded)
            remove("paused")
        })
    }

    private fun sealMetadata(json: String): String {
        val cipher = crypto.encrypt(AUTO_BACKUP_ALIAS, json.encodeToByteArray())

        return Base64.getEncoder().encodeToString(cipher.iv + cipher.cipherText)
    }

    private fun unseal(encoded: String): ByteArray {
        val bytes = Base64.getDecoder().decode(encoded)
        return crypto.decrypt(AUTO_BACKUP_ALIAS, bytes.copyOf(12), bytes.copyOfRange(12, bytes.size))
    }

    private fun schedule(): DriveSchedule {
        val plain = unseal(checkNotNull(prefs.getString("schedule", null)))
        return Json.decodeFromString<DriveSchedule>(plain.decodeToString())
    }

    suspend fun resumePendingSave(access: WalletSession): BackupHistory? = writes.withLock {
        finishRegistration(access)
    }

    override suspend fun observe(access: WalletSession) = withContext(io) {
        store.requireAccess(access)
        val owner = profile.getUserId()
        val inventory = db.invalidationTracker.createFlow("wallet_profile", "addresses", "central_address")

        // Новый журнал может появиться без изменений в Room, например после сбоя записи файла.
        combine(inventory, registrations) { _, _ -> Unit }.conflate().collect {
            requireOwner(owner, access)
            if (!prefs.contains("schedule") && !prefs.contains(registrationKey(owner))) return@collect

            refreshAutomaticBackup(owner, access)
        }
    }

    private suspend fun refreshAutomaticBackup(owner: Long, access: WalletSession) {
        try {
            resumePendingSave(access)

            writes.withLock {
                if (enabled) refresh(schedule(), access)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            requireOwner(owner, access)

            if (prefs.contains("schedule")) prefs.edit { putBoolean("paused", true) }

            // ForegroundSync повторно открывает подписку после временного сбоя.
            if (failure.isRetryable()) throw failure

            Log.w("WalletBackups", "Автокопирование приостановлено (${failure.javaClass.simpleName})")
        }
    }

    private fun Exception.isRetryable(): Boolean = when (this) {
        is DriveBackupDestinationUnavailable, is WrongDrive -> false
        is IOException, is NetworkError.TimeoutError, is NetworkError.ConnectionError -> true
        is NetworkError.HttpError -> isTooManyRequests || isServerError
        is ApiException -> isTooManyRequests || (httpCode ?: 0) in 500..599
        else -> false
    }

    private suspend fun refresh(saved: DriveSchedule, access: WalletSession) {
        requireOwner(saved.owner, access)

        val plan = if (saved.pending == null) saved else finishUpdate(saved, access)

        val inventory = store.inventory(access)
        val selected = inventory.wallets.filter { it.address in plan.roots }
        check(selected.size == plan.roots.size && (plan.reserve == null || plan.reserve == inventory.reserve))
        requireOwner(plan.owner, access)
        if (revision(selected, plan.reserve) == plan.revision) {
            if (paused) prefs.edit { remove("paused") }
            return
        }

        val history = devices.listBackups()
        val active = history.backups.filterNot { it.revoked }.map { it.id }
        check(plan.versions.all { it.backupId in active })

        val material = unseal(plan.protectedKey)
        val key = try {
            WalletFile.unwrap(material)
        } finally {
            material.fill(0)
        }

        val file = key.use {
            store.snapshot(plan.roots, plan.reserve, access).use { archive -> seal(archive, it, null) }
        }

        // Журнал сохраняет тот же зашифрованный файл и его ID до открытия потока записи.
        val update = PendingDriveVersion(
            registration = file.registration,
            revision = file.revision,
            digest = documents.fingerprint(file.bytes),
            encryptedFile = Base64.getEncoder().encodeToString(file.bytes),
        )
        val pending = plan.copy(pending = update)
        requireOwner(plan.owner, access)
        saveSchedule(pending)

        finishUpdate(pending, access)
    }

    private suspend fun writePendingVersion(
        plan: DriveSchedule,
        update: PendingDriveVersion,
        access: WalletSession,
    ): String {
        requireOwner(plan.owner, access)
        val oldest = plan.versions.first()
        val target = oldest.uri.toUri()

        try {
            if (!documents.isDrive(target) || !documents.hasAccess(target)) throw DriveBackupDestinationUnavailable()

            val current = documents.read(target)
            val digest = documents.fingerprint(current)
            if (digest == update.digest) return digest

            val stored = update.encryptedFile
            if (stored == null) {
                // Старый журнал с целой исходной версией можно безопасно отбросить.
                if (digest == oldest.digest) return digest
                throw DriveBackupDestinationUnavailable()
            }

            val bytes = Base64.getDecoder().decode(stored)
            check(documents.fingerprint(bytes) == update.digest)
            if (digest != oldest.digest && !WalletFile.isIncompleteCopyOf(current, bytes)) {
                throw DriveBackupDestinationUnavailable()
            }

            requireOwner(plan.owner, access)
            documents.write(target, bytes, previous = digest)

            return update.digest
        } catch (error: SecurityException) {
            throw DriveBackupDestinationUnavailable(error)
        }
    }

    private suspend fun finishUpdate(plan: DriveSchedule, access: WalletSession): DriveSchedule {
        val update = checkNotNull(plan.pending)
        val digest = writePendingVersion(plan, update, access)
        requireOwner(plan.owner, access)
        val next = plan.resolve(digest)
        val previousId = plan.versions.first().backupId
        if (digest == update.digest) {
            register(plan.owner, update.registration, drive = true, access = access)
            if (next.versions.none { it.backupId == previousId }) {
                requireOwner(plan.owner, access)
                devices.revokeBackup(previousId)
            }
        }

        requireOwner(plan.owner, access)
        saveSchedule(next)

        return next
    }

    private companion object {
        const val REGISTRATION_PREFIX = "pending_registration/"
    }

    private fun registrationKey(owner: Long) = "$REGISTRATION_PREFIX$owner"

    private fun saveRegistration(pending: PendingBackupRegistration) {
        val encoded = sealMetadata(Json.encodeToString(pending))

        check(prefs.editAndCommit { putString(registrationKey(pending.owner), encoded) })

        registrations.update { it + 1 }
    }

    private fun hasPendingRegistration() = prefs.all.keys.any { it.startsWith(REGISTRATION_PREFIX) }

    private fun readRegistration(key: String): PendingBackupRegistration? {
        val encoded = prefs.getString(key, null) ?: return null
        if (!crypto.hasKey(AUTO_BACKUP_ALIAS)) {
            // После экстренного удаления прежние записи нельзя открыть новым ключом.
            val registrations = prefs.all.keys.filter { it.startsWith(REGISTRATION_PREFIX) }
            check(prefs.editAndCommit { registrations.forEach { remove(it) } })

            return null
        }

        return Json.decodeFromString<PendingBackupRegistration>(unseal(encoded).decodeToString())
    }
}
