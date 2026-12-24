package com.profpay.wallet.recovery

import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteConstraintException
import android.provider.MediaStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.common.WalletSpace
import com.profpay.core.crypto.WalletFile
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.database.AUTOMATIC_AML_MIGRATION
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.HISTORY_MIGRATION
import com.profpay.core.database.TRANSFER_ATTEMPT_MIGRATION
import com.profpay.core.database.TRANSFER_RESERVATION_MIGRATION
import com.profpay.core.database.ACTIVE_WALLET_SELECTION_MIGRATION
import com.profpay.core.database.AML_PAYMENT_IDENTITY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_HISTORY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_RETRY_MIGRATION
import com.profpay.core.database.BALANCE_RETRY_MIGRATION
import com.profpay.core.database.INCOMING_PUSH_MIGRATION
import com.profpay.core.database.NOTIFICATION_TARGET_MIGRATION
import com.profpay.core.database.WALLET_HISTORY_INDEX_MIGRATION
import com.profpay.core.database.WALLET_SYNC_STATUS_MIGRATION
import com.profpay.core.database.WALLET_SYNC_MIGRATION
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransactionStatusCode
import com.profpay.core.database.entities.wallet.TransactionType
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.CryptoManager
import com.profpay.core.common.ext.editAndCommit
import com.profpay.core.security.InstallationSecret
import com.profpay.core.security.KeystoreCryptoManager
import com.profpay.core.security.backup.AUTO_BACKUP_ALIAS
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.core.tron.impl.AddressUtilitiesImpl
import com.profpay.data.user.local.ProfileMergeAttempts
import com.profpay.data.user.repository.AppStateRepositoryImpl
import com.profpay.data.user.repository.local.ProfileRepositoryImpl
import com.profpay.data.wallet.api.PublicWalletApi
import com.profpay.data.wallet.api.WalletApi
import com.profpay.data.wallet.local.ActiveWalletManagerImpl
import com.profpay.data.wallet.operation.SystemTrxOperation
import com.profpay.data.wallet.repository.ReissueCentralAddressRepositoryImpl
import com.profpay.data.wallet.repository.WalletCreationRepositoryImpl
import com.profpay.data.wallet.repository.WalletGenerationRepositoryImpl
import com.profpay.data.wallet.repository.WalletRepositoryImpl
import com.profpay.data.wallet.repository.local.AddressLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.CentralAddressLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.ReserveKeyStorage
import com.profpay.data.wallet.security.EmergencyProtection
import com.profpay.data.wallet.security.WalletAuthProviderImpl
import com.profpay.domain.backup.RestoreWalletBackup
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.exception.WalletError
import com.profpay.domain.wallet.model.AddressType
import com.profpay.domain.wallet.model.CentralAddressParams
import com.profpay.domain.wallet.model.CentralAddressResult
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.WalletDataResult
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.data.backup.document.BackupDocuments
import com.profpay.core.security.lock.WalletSession
import com.profpay.domain.wallet.exception.BackupImportInterrupted
import com.profpay.data.backup.ImportWalletBackup
import com.profpay.domain.wallet.exception.ReserveConflict
import com.profpay.data.backup.WalletArchive
import com.profpay.data.backup.WalletBackupStore
import com.profpay.data.backup.WalletEntry
import com.profpay.data.user.local.InstallationEnrollmentStore
import com.profpay.data.user.local.UserAgreementPreferences
import com.profpay.data.wallet.security.WalletOwnershipProofs
import com.profpay.data.wallet.security.WalletProfileSynchronization
import com.profpay.domain.wallet.usecase.RestoreLocalProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.util.UUID

class EnrollmentStorageTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val addresses = db.getAddressDao()
    private val profiles = ProfileRepositoryImpl(db.getProfileDao())
    private val state = AppStateRepositoryImpl(db.getProfileDao(), db.getWalletProfileDao())
    private val crypto = KeystoreCryptoManager()
    private val tron = AddressUtilitiesImpl()
    private val aliases = mutableSetOf<String>()
    private val scope = CoroutineScope(Dispatchers.IO)
    private val file = File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb")
    private val installationName = "enrollment-test-${UUID.randomUUID()}"

    @get:Rule val migration = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    private val remote = object : WalletRepository by Mockito.mock(WalletRepository::class.java) {
        override suspend fun getWalletData(address: String) =
            Result.success(WalletDataResult(10, (1..6).toList(), ""))
    }
    private val storage = WalletCreationRepositoryImpl(profiles, crypto, db, tron, remote, Dispatchers.IO)
    private val profile = UserProfile(
        userId = 10,
        appId = UUID.randomUUID().toString(),
        deviceToken = UUID.randomUUID().toString(),
        isActive = false,
    )

    private val keys = object : PrivateKeyProvider {
        override suspend fun resolve(walletAddress: WalletAddressLocal): ByteArray {
            val cipher = db.getWalletProfileDao().getWalletCipherData(walletAddress.walletId)
            val root = addresses.getGeneralAddressByWalletId(walletAddress.walletId)
            val entropy = crypto.decrypt(root, cipher.iv, cipher.cipherText)

            return try {
                tron.derivePrivateKeyFromEntropy(entropy, walletAddress.sotDerivationIndex)
            } finally {
                entropy.fill(0)
            }
        }

        override suspend fun resolveHex(walletAddress: WalletAddressLocal) = ByteUtils.toHex(resolve(walletAddress))
    }

    private fun reserve(database: AppDatabase, keyManager: CryptoManager = crypto) = CentralAddressLocalRepositoryImpl(
        database.getCentralAddressDao(),
        ReserveKeyStorage(keyManager, tron),
        AddressLocalRepositoryImpl(addresses),
        keys,
        Dispatchers.IO,
    )

    private fun installationSecret(): InstallationSecret {
        val isolatedContext = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int) =
                context.getSharedPreferences(installationName, mode)
        }
        val isolatedCrypto = object : CryptoManager by crypto {
            override fun encrypt(alias: String, plainText: ByteArray) =
                crypto.encrypt(installationName, plainText).also { aliases.add(installationName) }

            override fun decrypt(alias: String, iv: ByteArray, cipherText: ByteArray) =
                crypto.decrypt(installationName, iv, cipherText)
        }

        return InstallationSecret(isolatedContext, isolatedCrypto)
    }

    @After
    fun close() {
        scope.cancel()
        db.close()
        file.delete()
        context.deleteSharedPreferences(installationName)
        aliases.forEach(crypto::deleteKey)
    }

    @Test
    fun verifiedMergeOnlyRebindsTheOriginalInstallationWithoutReplacingItsWallet() = runBlocking {
        val id = storage.insertNewCryptoAddresses(wallet(), profile)
        val before = addresses.getWalletAddresses(id).map { it.address }
        val merged = profile.copy(userId = 11L, replacedUserId = profile.userId)

        assertTrue(runCatching { profiles.create(merged.copy(replacedUserId = 12L)) }.isFailure)
        assertTrue(runCatching { profiles.create(merged.copy(appId = UUID.randomUUID().toString())) }.isFailure)
        assertEquals(profile.userId, profiles.getUserId())

        profiles.create(merged)

        assertEquals(merged.userId, profiles.getUserId())
        assertEquals(before, addresses.getWalletAddresses(id).map { it.address })
        assertEquals(1, db.getWalletProfileDao().getWalletsCount())
    }

    @Test
    fun approvedBackupMergeResumesAfterLocalRollbackAndKeepsWalletReserveAndHistory() = runBlocking {
        val name = "$installationName-merge"
        val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val first = storage.insertNewCryptoAddresses(wallet(), profile)
        val original = addresses.getWalletAddresses(first)
        val root = original.single { it.isGeneralAddress }
        val walletSelection = PreferenceDataStoreFactory.create(scope = scope) { file }
        val active = ActiveWalletManagerImpl(walletSelection, db)
        active.setActiveWallet(first)

        val pin = Mockito.mock(PinManager::class.java)
        Mockito.`when`(pin.hasPin()).thenReturn(true)
        val lock = AppLockManager(pin).also { it.unlock() }
        val reserve = reserve(db)
        val system = tron.generateSingleAddress()
        aliases.add("profpay.reserve.v1:" + system.address)
        reserve.insert(
            CentralAddressLocal(address = system.address, publicKey = system.publicKey, privateKey = system.privateKey),
        )
        val transfer = TransactionEntity(
            txId = UUID.randomUUID().toString(), senderAddressId = null, senderAddress = system.address,
            receiverAddress = root.address,
            receiverAddressId = root.addressId, walletId = first, tokenName = "TRX", amount = BigInteger.TEN,
            timestamp = 1L, status = "SUCCESS", statusCode = 1, type = 0,
        )
        db.getTransactionsDao().insertRow(transfer)
        val existingHistory = db.getTransactionsDao().events(transfer.txId, first)

        val incoming = wallet()
        val imported = incoming.addresses.single { it.derivationIndex == 0 }.address
        val password = UUID.randomUUID().toString().toCharArray()
        val entry = WalletEntry("Imported", imported, incoming.entropy, (1..6).toList(), emptyList())
        val fileBytes = WalletArchive(99L, listOf(entry), null)
            .use { archive -> WalletFile.derive(password).use(archive::seal) }
        var approvedAttempt: String? = null
        var attempts = 0
        val api = object : ProfileRestoreRepository {
            override suspend fun restore(
                profile: LocalProfileForRestore,
                sign: suspend (String, ByteArray) -> String,
            ): UserProfile {
                assertEquals(this@EnrollmentStorageTest.profile.userId, profile.expectedUserId)
                assertEquals(listOf(root.address, imported), profile.wallets.map { it.general.address })
                assertEquals(128, sign(root.address, "test merge".encodeToByteArray()).length)
                assertEquals(128, sign(imported, "test merge".encodeToByteArray()).length)
                val attempt = checkNotNull(profile.mergeAttemptId)
                if (approvedAttempt == null) {
                    assertEquals("approved", profile.mergeToken)
                    approvedAttempt = attempt
                } else {
                    assertEquals(approvedAttempt, attempt)
                    assertEquals(null, profile.mergeToken)
                }

                if (++attempts == 2) {
                    lock.lock()
                    lock.unlock()
                }

                return this@EnrollmentStorageTest.profile.copy(appId = profile.appId, mergeAttemptId = attempt)
            }
        }

        fun importer(): ImportWalletBackup {
            val backups = WalletBackupStore(
                db, crypto, reserve, profiles, storage, active, tron, lock,
            )
            val installation = InstallationEnrollmentStore(
                preferences, profiles, installationSecret(), { error("Test device token missing") }, Dispatchers.IO,
            )

            val restore = RestoreWalletBackup(
                state, installation, UserAgreementPreferences(preferences, Dispatchers.IO),
                AddressLocalRepositoryImpl(addresses), WalletOwnershipProofs(tron, keys),
                api, remote, ProfileMergeAttempts(preferences),
            )

            return ImportWalletBackup(backups, restore)
        }

        val sqlite = db.openHelper.writableDatabase
        sqlite.execSQL("CREATE TRIGGER stop_import BEFORE INSERT ON wallet_profile BEGIN SELECT RAISE(ABORT, 'test stop'); END")
        val initialAccess = WalletSession(active.activeWalletSelection.value, checkNotNull(lock.unlockedSession.value))

        try {
            WalletArchive.open(fileBytes, password).use { archive ->
                val failed = runCatching { importer().restore(archive, setOf(imported), false, "approved", initialAccess) }
                assertTrue(failed.exceptionOrNull() is SQLiteConstraintException)
            }
            assertTrue(approvedAttempt != null)
            assertEquals(1, db.getWalletProfileDao().getWalletsCount())
            assertEquals(null, addresses.getAddressEntityByAddress(imported))

            sqlite.execSQL("DROP TRIGGER stop_import")
            WalletArchive.open(fileBytes, password).use { archive ->
                val interrupted = runCatching { importer().restore(archive, setOf(imported), false, null, initialAccess) }
                assertTrue(interrupted.exceptionOrNull() is BackupImportInterrupted)
            }
            assertEquals(1, db.getWalletProfileDao().getWalletsCount())
            assertEquals(null, addresses.getAddressEntityByAddress(imported))

            val newAccess = WalletSession(active.activeWalletSelection.value, checkNotNull(lock.unlockedSession.value))
            WalletArchive.open(fileBytes, password).use { archive ->
                importer().restore(archive, setOf(imported), false, null, newAccess)
            }

            assertEquals(3, attempts)
            assertEquals(2, db.getWalletProfileDao().getWalletsCount())
            val savedWallet = checkNotNull(addresses.getAddressEntityByAddress(imported))
            assertEquals("Imported", db.getWalletProfileDao().getWalletNameById(savedWallet.walletId))
            assertEquals(first, active.activeWalletId)
            assertEquals(profile.userId, profiles.getUserId())
            assertEquals(profile.appId, profiles.getAppId())
            assertEquals(original, addresses.getWalletAddresses(first))
            assertEquals(existingHistory, db.getTransactionsDao().events(transfer.txId, first))
            assertEquals(system.address, reserve.get()?.address)
            assertTrue(reserve.get()?.privateKey == system.privateKey)
            assertFalse(preferences.all.values.contains(approvedAttempt))

            val auth = WalletAuthProviderImpl(addresses, active, keys, lock, db.getProfileDao(), installationSecret())
            assertEquals(root.address, auth.signPayload("original test wallet").address)
            active.setActiveWallet(savedWallet.walletId)
            assertEquals(imported, auth.signPayload("imported test wallet").address)
        } finally {
            password.fill('\u0000')
            context.deleteSharedPreferences(name)
        }
    }

    @Test
    fun collisionRollsBackProfileWalletAndAllChildren() = runBlocking {
        val data = wallet()
        val collision = data.copy(addresses = listOf(data.addresses.first(), data.addresses.first()))

        assertTrue(runCatching { storage.insertNewCryptoAddresses(collision, profile) }.isFailure)
        assertEquals(AppState.NotRegistered, state.getAppState())
        assertTrue(addresses.getWalletAddresses(1).isEmpty())
        assertTrue(db.getTokenDao().names(1).isEmpty())

        val id = storage.insertNewCryptoAddresses(data, profile)
        assertEquals(7, addresses.getWalletAddresses(id).size)
        assertEquals(1, db.getWalletProfileDao().getWalletsCount())

        val other = profile.copy(userId = 11)
        assertTrue(runCatching { storage.insertNewCryptoAddresses(wallet(), other) }.isFailure)
        assertEquals(profile.userId, profiles.getUserId())
        assertEquals(1, db.getWalletProfileDao().getWalletsCount())
    }

    @Test
    fun anotherPhoneCanRotateCellsWithoutLosingBalancesOrReactivatingArchives() = runBlocking {
        val id = storage.insertNewCryptoAddresses(wallet(), profile)
        val other = storage.insertNewCryptoAddresses(wallet(), profile)
        val untouched = addresses.getWalletAddresses(other)
        val original = addresses.getWalletAddresses(id)
        val owner = original.first().address
        val old = original[2]
        val oldId = checkNotNull(old.addressId)
        val tokenId = db.getTokenDao().getTokenIdByAddressIdAndTokenName(oldId, "TRX")
        db.getTokenDao().updateTronBalanceViaId(BigInteger.TEN, oldId, "TRX")

        val updated = listOf(1, 8, 3, 4, 5, 6)
        repeat(2) { storage.synchronizeCells(id, owner, updated) }

        val rows = addresses.getWalletAddresses(id)
        assertEquals(9, rows.size)
        assertEquals(old.copy(sotIndex = -1), rows[2])
        assertEquals(-1, rows[7].sotIndex.toInt())
        assertEquals(2, rows[8].sotIndex.toInt())
        assertEquals(tokenId, db.getTokenDao().getTokenIdByAddressIdAndTokenName(oldId, "TRX"))
        assertEquals(BigInteger.TEN, db.getTokenDao().balance(tokenId))
        assertEquals(2, db.getTokenDao().names(checkNotNull(rows[8].addressId)).size)

        assertTrue(runCatching { storage.synchronizeCells(id, owner, (1..6).toList()) }.isFailure)
        assertTrue(runCatching { storage.synchronizeCells(id, owner, listOf(8, 8, 3, 4, 5, 6)) }.isFailure)
        assertEquals(rows, addresses.getWalletAddresses(id))
        assertEquals(untouched, addresses.getWalletAddresses(other))
    }

    @Test
    fun missingProfileAndPartialWalletPreserveOriginalRows() = runBlocking {
        val data = wallet()
        val id = storage.insertNewCryptoAddresses(data.copy(addresses = data.addresses.take(2)))
        assertEquals(AppState.NeedsProfileRestore, state.getAppState())

        val original = addresses.getWalletAddresses(id)
        val addressId = checkNotNull(original.first().addressId)
        val tokenId = db.getTokenDao().getTokenIdByAddressIdAndTokenName(addressId, "TRX")
        db.getTokenDao().updateTronBalanceViaId(BigInteger.TEN, addressId, "TRX")

        repeat(2) {
            storage.repairIncompleteWallet(id)
            profiles.create(profile)
        }

        val rows = addresses.getWalletAddresses(id)
        assertEquals(data.addresses.map { it.address }, rows.map { it.address })
        assertEquals(original, rows.take(2))
        assertEquals(tokenId, db.getTokenDao().getTokenIdByAddressIdAndTokenName(addressId, "TRX"))
        assertEquals(AppState.Registered(10, checkNotNull(profile.appId), 1), state.getAppState())

        val balance = addresses.getAddressWithTokensFlow(addressId, "Tron").first()
        assertTrue(balance.tokens.any { it.token.balance == BigInteger.TEN })
    }

    @Test
    fun firstSelectionAndSwitchUseTheCurrentSigningKey() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        val selection = ActiveWalletManagerImpl(store, db)
        selection.restoreSelection()
        val pin = Mockito.mock(PinManager::class.java)
        Mockito.`when`(pin.hasPin()).thenReturn(true)
        val lock = AppLockManager(pin)
        lock.unlock()

        val auth = WalletAuthProviderImpl(
            addresses, selection, keys, lock, db.getProfileDao(),
            installationSecret(),
        )
        assertFalse(selection.hasActiveWallet())
        assertFalse(auth.hasWallet())
        assertTrue(runCatching { auth.signPayload("test") }.exceptionOrNull() is IOException)

        val first = storage.insertNewCryptoAddresses(wallet(), profile)
        selection.setActiveWallet(first)
        assertEquals(addresses.getGeneralAddressByWalletId(first), auth.signPayload("first").address)

        val second = storage.insertNewCryptoAddresses(wallet(), profile)
        selection.setActiveWallet(second)
        assertEquals(addresses.getGeneralAddressByWalletId(second), auth.signPayload("second").address)

        lock.lock()
        assertTrue(runCatching { auth.signPayload("locked") }.exceptionOrNull() is IOException)

        db.getWalletProfileDao().deleteWalletProfile(second)
        withTimeout(3_000) {
            while (auth.hasWallet()) delay(20)
        }

        selection.restoreSelection()
        assertEquals(first, selection.activeWalletId)
    }

    @Test
    fun encryptedDocumentCanRotateButNeverReplacesAnExternallyChangedVersion() {
        val documents = BackupDocuments(context)
        val alias = UUID.randomUUID().toString()
        aliases.add(alias)

        val password = UUID.randomUUID().toString().toCharArray()
        val (first, sealed) = WalletFile.derive(password).use { key ->
            val encrypted = key.encrypt(ByteArray(96))
            val wrapped = key.wrap { material -> crypto.encrypt(alias, material) }

            encrypted to wrapped
        }

        val payload = UUID.randomUUID().toString().encodeToByteArray()
        val material = crypto.decrypt(alias, sealed.iv, sealed.cipherText)
        val updated = try {
            WalletFile.unwrap(material).use { it.encrypt(payload) }
        } finally {
            material.fill(0)
        }

        val metadata = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "test-$alias.ppwallet")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, metadata))

        try {
            assertFalse(documents.isDrive(uri))
            documents.write(uri, first)
            val previous = documents.fingerprint(first)
            val partial = updated.copyOf(updated.size / 2)
            documents.write(uri, partial, previous)
            val interrupted = documents.read(uri)
            assertTrue(WalletFile.isIncompleteCopyOf(interrupted, updated))

            documents.write(uri, updated, documents.fingerprint(interrupted))
            assertArrayEquals(payload, WalletFile.open(documents.read(uri), password))

            val staleWrite = runCatching { documents.write(uri, first, previous) }
            assertTrue(staleWrite.exceptionOrNull() is IllegalStateException)
            assertArrayEquals(updated, documents.read(uri))
        } finally {
            password.fill('\u0000')
            resolver.delete(uri, null, null)
        }
    }

    @Test
    fun walletFileRestoresOriginalRowsAndNeverReplacesAnotherReserve() = runBlocking {
        val preferences = PreferenceDataStoreFactory.create(scope = scope) { file }
        val active = ActiveWalletManagerImpl(preferences, db)
        val pins = Mockito.mock(PinManager::class.java)
        Mockito.`when`(pins.hasPin()).thenReturn(true)
        val lock = AppLockManager(pins)
        lock.unlock()

        val central = reserve(db)
        val backups = WalletBackupStore(
            db, crypto, central, profiles, storage, active, tron, lock,
        )

        val first = storage.insertNewCryptoAddresses(wallet(), profile)
        val other = storage.insertNewCryptoAddresses(wallet(), profile)
        active.setActiveWallet(other)
        val access = WalletSession(active.activeWalletSelection.value, checkNotNull(lock.unlockedSession.value))
        val rows = addresses.getWalletAddresses(first)
        val otherRows = addresses.getWalletAddresses(other)
        val root = rows.single { it.isGeneralAddress }

        val system = tron.generateSingleAddress()
        aliases.add("profpay.reserve.v1:" + system.address)
        central.insert(CentralAddressLocal(address = system.address, publicKey = system.publicKey, privateKey = system.privateKey))
        val tx = TransactionEntity(
            txId = UUID.randomUUID().toString(), receiverAddressId = root.addressId, receiverAddress = root.address,
            senderAddressId = null, senderAddress = system.address, walletId = first, tokenName = "TRX",
            amount = BigInteger.TEN, timestamp = 1L, status = "SUCCESS", type = 0, statusCode = 1,
        )
        db.getTransactionsDao().insertRow(tx)

        val password = UUID.randomUUID().toString().toCharArray()
        val encrypted = backups.snapshot(setOf(root.address), system.address).use { archive ->
            WalletFile.derive(password).use(archive::seal)
        }
        val beforeHistory = db.getTransactionsDao().events(tx.txId, first)

        active.deleteWallet(first)
        assertEquals(other, active.activeWalletId)
        assertTrue(central.get()?.privateKey == system.privateKey)
        assertEquals(beforeHistory, db.getTransactionsDao().events(tx.txId, first))

        crypto.deleteKey(root.address)
        crypto.deleteKey("profpay.reserve.v1:" + system.address)

        WalletArchive.open(encrypted, password).use { archive ->
            val entry = archive.entries.single()
            val prepared = listOf(backups.prepare(entry, entry.active))
            val reserve = backups.systemAddress(checkNotNull(archive.reserve))
            val conflict = reserve.copy(address = otherRows.first().address)
            val failure = runCatching { backups.commit(prepared, conflict, profile, access) }.exceptionOrNull()
            assertTrue(failure is ReserveConflict)
            assertEquals(1, db.getWalletProfileDao().getWalletsCount())

            backups.commit(prepared, reserve, profile, access)
            backups.commit(prepared, reserve, profile, access)
        }

        assertEquals(2, db.getWalletProfileDao().getWalletsCount())
        assertEquals(rows, addresses.getWalletAddresses(first))
        assertEquals(otherRows, addresses.getWalletAddresses(other))
        assertEquals(other, active.activeWalletId)
        assertEquals(beforeHistory, db.getTransactionsDao().events(tx.txId, first))
        assertTrue(central.get()?.privateKey == system.privateKey)
    }

    @Test
    fun creatingAndReplacingReserveKeepsItsHistoryAndResetsBalanceForTheNewAddress() = runBlocking {
        val source = reserve(db)
        val pin = Mockito.mock(PinManager::class.java)
        Mockito.`when`(pin.hasPin()).thenReturn(true)
        val lock = AppLockManager(pin).apply { unlock() }
        val selection = Mockito.mock(ActiveWalletManager::class.java)
        val operations = SystemTrxOperation(source, lock, WalletDocumentAccess(selection, lock), Dispatchers.IO)

        assertTrue(operations.observeSummary().first() == null)
        operations.createReserve()
        val original = checkNotNull(db.getCentralAddressDao().getCentralAddress())
        aliases.add("profpay.reserve.v1:" + original.address)
        assertTrue(operations.observeSummary().first()?.keyAvailable == true)
        source.updateTrxBalance(BigInteger.TEN)
        assertEquals(BigInteger.TEN, operations.observeSummary().first()?.trxBalance)

        val transfers = db.getTransactionsDao()
        val tx = TransactionEntity(
            txId = UUID.randomUUID().toString(),
            receiverAddressId = null,
            receiverAddress = original.address,
            senderAddressId = null,
            senderAddress = "fixture",
            walletId = 0,
            tokenName = "TRX",
            amount = BigInteger.TEN,
            timestamp = 1L,
            status = "SUCCESS",
            type = TransactionType.CENTRAL_ADDRESS.index,
            statusCode = TransactionStatusCode.SUCCESS.index,
        )
        transfers.insertRow(tx)
        val saved = transfers.getTransactionByTxId(tx.txId)

        val requests = mutableListOf<CentralAddressParams>()
        val acceptingApi = object : WalletRepository by remote {
            override suspend fun setCentralAddress(params: CentralAddressParams): Result<CentralAddressResult> {
                requests += params

                return Result.success(
                    CentralAddressResult(1L, 10L, params.address, params.pubKey, AddressType.CENTRAL, true),
                )
            }
        }
        ReissueCentralAddressRepositoryImpl(source, acceptingApi, tron).changeCentralAddress().getOrThrow()

        val replacement = checkNotNull(db.getCentralAddressDao().getCentralAddress())
        aliases.add("profpay.reserve.v1:" + replacement.address)
        assertEquals(CentralAddressParams(replacement.address, replacement.publicKey), requests.single())
        assertTrue(replacement.address != original.address)
        assertEquals(original.centralId, replacement.centralId)
        assertEquals(BigInteger.ZERO, operations.observeSummary().first()?.trxBalance)
        assertTrue(operations.observeSummary().first()?.keyAvailable == true)
        assertEquals(saved, transfers.getTransactionByTxId(tx.txId))
    }

    @Test
    fun reserveMigratesAndRestoresWithoutReplacingAnotherAddress() = runBlocking {
        val first = storage.insertNewCryptoAddresses(wallet(), profile)
        val second = storage.insertNewCryptoAddresses(wallet(), profile)
        val old = tron.generateSingleAddress()
        val dao = db.getCentralAddressDao()
        aliases.add("profpay.reserve.v1:" + old.address)
        dao.insertNewCentralAddress(CentralAddressEntity(old.address, old.publicKey, old.privateKey))
        dao.updateTrxBalance(BigInteger.TEN)

        val source = reserve(db)
        source.migrateLegacyKey()
        val saved = checkNotNull(dao.getCentralAddress())
        assertTrue(saved.privateKey.startsWith("profpay.reserve.v1:"))
        assertTrue(source.get()?.privateKey == old.privateKey)
        source.migrateLegacyKey()
        assertTrue(dao.getCentralAddress()?.privateKey == saved.privateKey)
        assertEquals(BigInteger.TEN, source.get()?.trxBalance)

        val backup = source.exportBackup(first)
        assertTrue(backup.copyOfRange(0, 12).decodeToString() == "ProfPayTRX1|")
        source.verifyBackup(first, backup)
        val corrupted = backup.copyOf()
        corrupted[corrupted.lastIndex] = (corrupted.last().toInt() xor 1).toByte()
        assertTrue(runCatching { source.restoreBackup(second, backup) }.isFailure)
        assertTrue(runCatching { source.restoreBackup(first, corrupted) }.isFailure)

        val transfers = db.getTransactionsDao()
        val tx = TransactionEntity(
            txId = UUID.randomUUID().toString(),
            receiverAddressId = null,
            receiverAddress = old.address,
            senderAddressId = null,
            senderAddress = "fixture",
            walletId = 0,
            tokenName = "TRX",
            amount = BigInteger.TEN,
            timestamp = 1L,
            status = "SUCCESS",
            type = TransactionType.CENTRAL_ADDRESS.index,
            statusCode = TransactionStatusCode.SUCCESS.index,
        )
        transfers.insertRow(tx)

        var decryptions = 0
        val observed = reserve(db, object : CryptoManager by crypto {
            override fun decrypt(alias: String, iv: ByteArray, cipherText: ByteArray): ByteArray {
                decryptions++
                return crypto.decrypt(alias, iv, cipherText)
            }
        })
        assertTrue(observed.observeSummary().first()?.keyAvailable == true)

        crypto.deleteKey("profpay.reserve.v1:" + old.address)
        val unavailable = checkNotNull(observed.observeSummary().first())
        assertFalse(unavailable.keyAvailable)
        assertEquals(old.address, unavailable.address)
        assertEquals(BigInteger.TEN, unavailable.trxBalance)
        assertEquals(0, decryptions)
        assertEquals(tx, transfers.getTransactionByTxId(tx.txId).copy(transactionId = null))
        assertTrue(source.get() == null)
        assertTrue(source.exists())
        assertTrue(runCatching { source.verifyBackup(first, backup) }.isFailure)
        assertFalse(crypto.hasKey("profpay.reserve.v1:" + old.address))

        val selection = Mockito.mock(ActiveWalletManager::class.java)
        Mockito.`when`(selection.activeWalletSelection).thenReturn(MutableStateFlow(ActiveWalletManager.Selection(first)))
        val lock = AppLockManager(Mockito.mock(PinManager::class.java)).apply { unlock() }
        val operations = SystemTrxOperation(source, lock, WalletDocumentAccess(selection, lock), Dispatchers.IO)

        fun pickedDocument() = checkNotNull(operations.beginDocument()).also { request ->
            assertTrue(operations.documentReturned(request))
        }

        operations.restoreBackup(pickedDocument()) { backup.inputStream() }

        val output = ByteArrayOutputStream()
        operations.saveBackup(pickedDocument(), { output }, { output.toByteArray().inputStream() })
        source.verifyBackup(first, output.toByteArray())

        assertTrue(observed.observeSummary().first()?.keyAvailable == true)
        assertEquals(tx, transfers.getTransactionByTxId(tx.txId).copy(transactionId = null))
        assertTrue(source.get()?.privateKey == old.privateKey)
        assertEquals(BigInteger.TEN, source.get()?.trxBalance)
        assertEquals(saved.centralId, dao.getCentralAddress()?.centralId)

        val fresh = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val target = reserve(fresh)
            target.restoreBackup(first, backup)
            assertTrue(target.get()?.privateKey == old.privateKey)
            assertEquals(old.address, target.get()?.address)

            val replacement = tron.generateSingleAddress()
            aliases.add("profpay.reserve.v1:" + replacement.address)
            target.change(replacement.address, replacement.publicKey, replacement.privateKey)

            assertTrue(runCatching { target.restoreBackup(first, backup) }.isFailure)
            assertEquals(replacement.address, target.get()?.address)
        } finally {
            fresh.close()
        }
    }

    @Test
    fun invalidLegacyKeyIsNeverReplaced() = runBlocking {
        val original = tron.generateSingleAddress()
        val wrong = tron.generateSingleAddress()
        db.getCentralAddressDao().insertNewCentralAddress(
            CentralAddressEntity(original.address, original.publicKey, wrong.privateKey),
        )

        assertTrue(runCatching { reserve(db).migrateLegacyKey() }.isFailure)
        assertTrue(db.getCentralAddressDao().getCentralAddress()?.privateKey == wrong.privateKey)
    }

    @Test
    fun everySupportedUpgradePreservesWalletAndHistory() {
        for (version in 1..14) {
            val name = "upgrade-$version-${UUID.randomUUID()}"
            val old = tron.generateSingleAddress()
            aliases.add("profpay.reserve.v1:" + old.address)

            migration.createDatabase(name, version).use { sql ->
                sql.execSQL("INSERT INTO wallet_profile VALUES (7, 'Saved', X'01', X'02')")
                sql.execSQL("INSERT INTO addresses VALUES (9, 7, 'Tron', 'stored', 'public', 1, 0, 0)")
                sql.execSQL("INSERT INTO tokens (address_id, token_name, balance) VALUES (9, 'TRX', '21')")
                sql.execSQL(
                    """INSERT INTO transactions
                        (tx_id, sender_address_id, sender_address, receiver_address, wallet_id, token_name, timestamp, status)
                        VALUES ('saved', 9, 'stored', 'target', 7, 'TRX', 1, 'Success')""",
                )
                sql.execSQL(
                    "INSERT INTO central_address VALUES (5, ?, ?, ?, '18')",
                    arrayOf(old.address, old.publicKey, old.privateKey),
                )
            }

            migration.runMigrationsAndValidate(
                name, 15, true, HISTORY_MIGRATION, TRANSFER_ATTEMPT_MIGRATION,
                WALLET_SYNC_MIGRATION, TRANSFER_RESERVATION_MIGRATION, AUTOMATIC_AML_MIGRATION,
                WALLET_HISTORY_INDEX_MIGRATION, WALLET_SYNC_STATUS_MIGRATION, NOTIFICATION_TARGET_MIGRATION,
                ACTIVE_WALLET_SELECTION_MIGRATION, INCOMING_PUSH_MIGRATION,
                BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
            ).close()

            val upgraded = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            try {
                runBlocking {
                    reserve(upgraded).migrateLegacyKey()
                    assertEquals("Saved", upgraded.getWalletProfileDao().getWalletNameById(7))
                    assertEquals(1, upgraded.getTransactionsDao().events("saved", 7).size)
                    assertTrue(reserve(upgraded).get()?.privateKey == old.privateKey)
                    assertEquals(BigInteger.valueOf(18), reserve(upgraded).get()?.trxBalance)
                }
            } finally {
                upgraded.close()
                context.deleteDatabase(name)
            }
        }
    }

    @Test
    fun onlyTypedAddressNotFoundAllowsDiscovery() = runBlocking {
        val api = Mockito.mock(WalletApi::class.java)
        val wallets = WalletRepositoryImpl(api, Mockito.mock(PublicWalletApi::class.java), Json { ignoreUnknownKeys = true })

        for ((status, code) in listOf(404 to "ADDRESS_NOT_FOUND", 404 to "OTHER", 403 to "ADDRESS_NOT_FOUND")) {
            val body = """{"code":"$code","message":"Unavailable"}""".toResponseBody()
            Mockito.`when`(api.getWalletData("root")).thenReturn(Response.error(status, body))

            val failure = wallets.getWalletData("root").exceptionOrNull()
            assertEquals(status == 404 && code == "ADDRESS_NOT_FOUND", failure is WalletError.AddressNotFound)
        }
    }

    @Test
    fun profileRecoveryKeepsInstallationAfterLostResponseAndRelock() = runBlocking {
        val id = storage.insertNewCryptoAddresses(wallet())
        val rows = addresses.getWalletAddresses(id)
        val root = rows.single { it.isGeneralAddress }
        val name = UUID.randomUUID().toString()
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val reserve = reserve(db)
        val pin = Mockito.mock(PinManager::class.java)
        Mockito.`when`(pin.hasPin()).thenReturn(false)
        val lock = AppLockManager(pin).apply { unlock() }

        val system = tron.generateSingleAddress()
        aliases.add("profpay.reserve.v1:" + system.address)
        reserve.insert(CentralAddressLocal(address = system.address, publicKey = system.publicKey, privateKey = system.privateKey))

        val tx = TransactionEntity(
            txId = UUID.randomUUID().toString(),
            receiverAddressId = root.addressId,
            receiverAddress = root.address,
            senderAddressId = null,
            senderAddress = system.address,
            walletId = id,
            tokenName = "TRX",
            amount = BigInteger.TEN,
            timestamp = 1L,
            status = "SUCCESS",
            type = 0,
            statusCode = 1,
        )
        db.getTransactionsDao().insertRow(tx)

        check(prefs.editAndCommit {
            putString(InstallationEnrollmentStore.DEVICE_TOKEN, profile.deviceToken)
        })

        val attempts = mutableListOf<String>()
        var firstSecret: String? = null
        val service = object : ProfileRestoreRepository {
            override suspend fun restore(
                profile: LocalProfileForRestore,
                sign: suspend (String, ByteArray) -> String,
            ): UserProfile {
                attempts.add(profile.appId)
                val sentSecret = checkNotNull(profile.installationSecret)
                val previous = firstSecret
                if (previous == null) {
                    firstSecret = sentSecret
                } else {
                    assertTrue("Учётные данные установки изменились при повторе", sentSecret == previous)
                }
                val root = profile.wallets.single().general.address
                assertEquals(addresses.getGeneralAddressByWalletId(id), root)
                assertEquals(128, sign(root, "challenge".encodeToByteArray()).length)

                if (attempts.size == 1) throw IOException()
                if (attempts.size == 2) {
                    lock.lock()
                    lock.unlock()
                }

                return this@EnrollmentStorageTest.profile.copy(appId = profile.appId)
            }
        }

        fun recovery(): WalletProfileSynchronization {
            val installation = InstallationEnrollmentStore(
                prefs, profiles, installationSecret(), { error("Test device token missing") }, Dispatchers.IO,
            )
            val restore = RestoreLocalProfile(
                installation, state, storage, profiles, AddressLocalRepositoryImpl(addresses), reserve,
                service, WalletOwnershipProofs(tron, keys), { check(!lock.requiresUnlock()) },
                UserAgreementPreferences(prefs, Dispatchers.IO), Dispatchers.IO, ProfileMergeAttempts(prefs),
            )

            return WalletProfileSynchronization(restore, lock)
        }

        try {
            val originalSession = checkNotNull(lock.unlockedSession.value)
            val failure = runCatching { recovery().synchronize(originalSession) }.exceptionOrNull()
            assertTrue(failure?.javaClass?.simpleName, failure is IOException)
            assertFalse(profiles.exists())

            val relocked = runCatching { recovery().synchronize(originalSession) }.exceptionOrNull()
            assertTrue(relocked is CancellationException)
            assertFalse(profiles.exists())

            recovery().synchronize(checkNotNull(lock.unlockedSession.value))

            assertEquals(3, attempts.size)
            assertEquals(1, attempts.distinct().size)
            assertEquals(AppState.Registered(10, attempts.first(), 1), state.getAppState())
            assertEquals(rows, addresses.getWalletAddresses(id))
            assertEquals(system.address, reserve.get()?.address)
            assertEquals(BigInteger.TEN, db.getTransactionsDao().events(tx.txId, id).single().amount)
        } finally {
            context.deleteSharedPreferences(name)
        }
    }

    @Test
    fun removalNeedsAllBackupsAndRestoresHistoryAndReserveOffline() = runBlocking {
        val words = mutableListOf<String>()
        val first = storage.insertNewCryptoAddresses(wallet(words), profile)
        val second = storage.insertNewCryptoAddresses(wallet(words), profile)
        val original = addresses.getWalletAddresses(first)
        val root = original.single { it.isGeneralAddress }
        val secondRoot = addresses.getGeneralAddressByWalletId(second)

        val system = tron.generateSingleAddress()
        aliases.add("profpay.reserve.v1:" + system.address)
        val reserve = reserve(db)
        reserve.insert(
            CentralAddressLocal(
                address = system.address,
                publicKey = system.publicKey,
                privateKey = system.privateKey,
            ),
        )
        val backup = reserve.exportBackup(first)

        // Даже при совпадении адресов в двух профилях ключи в Keystore должны остаться независимыми.
        val sample = UUID.randomUUID().toString().encodeToByteArray()
        val secondary = listOf(root.address, "profpay.reserve.v1:" + system.address, AUTO_BACKUP_ALIAS)
            .map(WalletSpace.Secondary::storageName)
            .associateWith { alias ->
                aliases.add(alias)
                crypto.encrypt(alias, sample)
            }

        val transfers = db.getTransactionsDao()
        val tx = TransactionEntity(
            txId = UUID.randomUUID().toString(),
            receiverAddressId = root.addressId,
            receiverAddress = root.address,
            senderAddressId = null,
            senderAddress = system.address,
            walletId = first,
            tokenName = "TRX",
            amount = BigInteger.TEN,
            timestamp = 1L,
            status = "SUCCESS",
            type = 0,
            statusCode = 1,
        )
        transfers.insertRow(tx)

        val protection = protection()
        protection.trigger()
        assertTrue(crypto.hasKey(root.address))

        val check = protection.beginVerification()
        assertTrue(runCatching { check.verifyPhrase(words.last()) }.isFailure)
        check.verifyPhrase(words.first())
        assertTrue(runCatching { check.arm() }.isFailure)

        check.verifyPhrase(words.last())
        assertTrue(runCatching { check.verifyReserve(backup.dropLast(1).toByteArray()) }.isFailure)
        assertTrue(runCatching { check.arm() }.isFailure)
        check.verifyReserve(backup)
        check.arm()

        protection.trigger()
        protection.finishPending()
        assertFalse(protection.armed())
        assertFalse(crypto.hasKey(root.address))
        assertFalse(crypto.hasKey(secondRoot))
        assertTrue(reserve.get() == null)
        assertEquals(0, db.getWalletProfileDao().getWalletsCount())

        assertTrue(protection.secondaryWalletReady())
        for ((alias, encrypted) in secondary) {
            assertArrayEquals(sample, crypto.decrypt(alias, encrypted.iv, encrypted.cipherText))
        }

        val recovery = WalletGenerationRepositoryImpl(
            tron, remote, addresses, db.getWalletProfileDao(), crypto, NetworkMonitor(context), Dispatchers.IO,
        )
        recovery.recoverWalletFromMnemonic(words.first())
        storage.restoreDeletedWallet(recovery.recoveryResult.value as RecoveryResult.Success.Local)
        reserve.restoreBackup(first, backup)

        assertEquals(original, addresses.getWalletAddresses(first))
        assertEquals(BigInteger.TEN, transfers.events(tx.txId, first).single().amount)
        assertTrue(reserve.get()?.privateKey == system.privateKey)
        assertFalse(crypto.hasKey(secondRoot))
        assertEquals(1, db.getWalletProfileDao().getWalletsCount())
    }

    @Test
    fun changedKeySetAndExplicitDisarmPreserveAllKeys() = runBlocking {
        val words = mutableListOf<String>()
        storage.insertNewCryptoAddresses(wallet(words), profile)
        val protection = protection()
        val check = protection.beginVerification()
        check.verifyPhrase(words.single())

        check.arm()
        assertTrue(protection.armed())
        protection.disarm()
        protection.trigger()
        assertTrue(aliases.all(crypto::hasKey))

        check.arm()
        storage.insertNewCryptoAddresses(wallet(), profile)
        protection.trigger()

        assertFalse(protection.armed())
        assertTrue(aliases.all(crypto::hasKey))
        assertTrue(runCatching { check.arm() }.isFailure)
        assertEquals(2, db.getWalletProfileDao().getWalletsCount())
    }

    @Test
    fun expiredSessionCannotArmVerifiedBackupsOrRemoveKeys() = runBlocking {
        val words = mutableListOf<String>()
        storage.insertNewCryptoAddresses(wallet(words), profile)
        val protection = protection()
        val check = protection.beginVerification()
        check.verifyPhrase(words.single())

        val result = runCatching { check.arm { error("Session ended") } }

        assertEquals("Session ended", result.exceptionOrNull()?.message)
        assertFalse(protection.armed())
        assertTrue(aliases.all(crypto::hasKey))
        assertEquals(1, db.getWalletProfileDao().getWalletsCount())

        check.arm()
        assertTrue(protection.armed())
    }

    @Test
    fun addingSystemTrxRevokesTheOldBackupApproval() = runBlocking {
        val words = mutableListOf<String>()
        storage.insertNewCryptoAddresses(wallet(words), profile)
        val protection = protection()
        val check = protection.beginVerification()
        check.verifyPhrase(words.single())
        check.arm()

        val system = tron.generateSingleAddress()
        aliases.add("profpay.reserve.v1:" + system.address)
        reserve(db).insert(
            CentralAddressLocal(
                address = system.address,
                publicKey = system.publicKey,
                privateKey = system.privateKey,
            ),
        )

        assertFalse(protection.armed())
        protection.trigger()
        assertTrue(aliases.all(crypto::hasKey))
    }

    @Test
    fun interruptedKeyRemovalResumesBeforeUnlock() = runBlocking {
        val words = mutableListOf<String>()
        repeat(2) { storage.insertNewCryptoAddresses(wallet(words), profile) }

        val interrupted = object : CryptoManager by crypto {
            var attempts = 0

            override fun deleteKey(alias: String) {
                if (alias in aliases && ++attempts == 2) throw IOException("Storage unavailable")
                crypto.deleteKey(alias)
            }
        }

        val protection = protection(interrupted)
        val check = protection.beginVerification()
        words.forEach { check.verifyPhrase(it) }
        check.arm()

        assertTrue(runCatching { protection.trigger() }.isFailure)
        assertEquals(2, db.getWalletProfileDao().getWalletsCount())
        assertEquals(1, aliases.count(crypto::hasKey))

        protection.finishPending()
        assertEquals(0, db.getWalletProfileDao().getWalletsCount())
        assertFalse(aliases.any(crypto::hasKey))
    }

    private suspend fun protection(manager: CryptoManager = crypto): EmergencyProtection {
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        val protection = EmergencyProtection(
            db, manager, keys, AddressLocalRepositoryImpl(addresses), ReserveKeyStorage(manager, tron),
            tron, PinManagerImpl(store, manager), store, Dispatchers.IO,
        )

        store.edit { it[booleanPreferencesKey("secondary_enabled")] = true }
        assertFalse(protection.secondaryWalletReady())
        assertTrue(runCatching { protection.beginVerification() }.isFailure)

        store.edit { it[booleanPreferencesKey("secondary_wallet_present")] = true }
        assertTrue(protection.secondaryWalletReady())

        return protection
    }

    private fun wallet(words: MutableList<String>? = null): WalletAddressesData {
        val generated = tron.generateAddressAndMnemonic()
        words?.add(generated.mnemonicPhrase)
        val source = generated.addressesWithKeysForM
        aliases.add(source.addresses.first().address)

        return WalletAddressesData(
            source.entropy,
            source.addresses.map {
                WalletAddressesData.AddressData(it.address, it.publicKey, it.indexSot, it.indexDerivationSot)
            },
        )
    }
}
