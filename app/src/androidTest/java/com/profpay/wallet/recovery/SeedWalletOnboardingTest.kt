package com.profpay.wallet.recovery

import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.security.CryptoManager
import com.profpay.core.common.ext.editAndCommit
import com.profpay.core.security.InstallationSecret
import com.profpay.core.security.KeystoreCryptoManager
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.core.tron.Tron
import com.profpay.core.tron.api.TronAccountsApi
import com.profpay.core.tron.api.TronEstimateApi
import com.profpay.core.tron.api.TronHttpApi
import com.profpay.core.tron.api.TronSmartContractApi
import com.profpay.core.tron.api.TronStakingApi
import com.profpay.core.tron.api.TronTransactionsApi
import com.profpay.core.tron.impl.AddressUtilitiesImpl
import com.profpay.data.user.local.ProfileMergeAttempts
import com.profpay.data.user.repository.AppStateRepositoryImpl
import com.profpay.data.user.repository.local.ProfileRepositoryImpl
import com.profpay.data.wallet.local.ActiveWalletManagerImpl
import com.profpay.data.wallet.mapper.WalletGenerationMapper
import com.profpay.data.wallet.repository.WalletCreationRepositoryImpl
import com.profpay.data.wallet.repository.local.AddressLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.CentralAddressLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.ReserveKeyStorage
import com.profpay.data.wallet.repository.local.WalletProfileLocalRepositoryImpl
import com.profpay.data.wallet.security.PrivateKeyProviderImpl
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.usecase.SaveOnboardingWallet
import com.profpay.feature.onboarding.operation.WalletOnboarding
import com.profpay.data.user.local.InstallationEnrollmentStore
import com.profpay.data.user.local.UserAgreementPreferences
import com.profpay.data.wallet.security.WalletOwnershipProofs
import com.profpay.domain.wallet.usecase.RestoreLocalProfile
import java.math.BigInteger
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito

class SeedWalletOnboardingTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "seed-import-${UUID.randomUUID()}"
    private val preferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val selectionFile = context.preferencesDataStoreFile(name)
    private val selections = PreferenceDataStoreFactory.create(scope = scope) { selectionFile }
    private val crypto = KeystoreCryptoManager()
    private val aliases = mutableSetOf<String>()
    private val tron = AddressUtilitiesImpl()
    private val server = MergeServer()
    private val walletApi = Mockito.mock(WalletRepository::class.java)

    @After
    fun close() {
        scope.cancel()
        context.deleteDatabase(name)
        context.deleteSharedPreferences(name)
        selectionFile.delete()
        aliases.forEach(crypto::deleteKey)
    }

    @Test
    fun seedImportFinishesConfirmedMergeAfterClientAndRoomAreReopened() = runBlocking {
        assertTrue(preferences.editAndCommit {
            putString(InstallationEnrollmentStore.DEVICE_TOKEN, UUID.randomUUID().toString())
        })

        val saved = withDatabase { db ->
            val client = Client(db)
            val first = WalletGenerationMapper.toGeneratedWalletData(tron.generateAddressAndMnemonic())
            val root = first.addresses.single { it.derivationIndex == 0 }.address
            aliases.add(root)

            assertEquals(WalletOnboarding.NextStep.Ready, client.onboarding().create(first))
            first.entropy.fill(0)
            val id = client.activeWallet.activeWalletId
            val rows = db.getAddressDao().getWalletAddresses(id)
            val reserve = checkNotNull(client.reserve.get()).address
            aliases.add("profpay.reserve.v1:$reserve")

            val tx = TransactionEntity(
                txId = UUID.randomUUID().toString(),
                senderAddressId = null,
                senderAddress = reserve,
                receiverAddressId = rows.single { it.isGeneralAddress }.addressId,
                receiverAddress = root,
                walletId = id,
                tokenName = "TRX",
                amount = BigInteger.TEN,
                timestamp = 1L,
                status = "SUCCESS",
                type = 0,
                statusCode = 1,
            )
            db.getTransactionsDao().insertRow(tx)

            val incoming = WalletGenerationMapper.toGeneratedWalletData(tron.generateAddressAndMnemonic())
            val imported = incoming.addresses.single { it.derivationIndex == 0 }.address
            aliases.add(imported)
            incoming.entropy.fill(0)

            val recovery = derive(incoming.mnemonicPhrase)
            val beforeWrite = CompletableDeferred<Unit>()
            val interruptedStorage = object : WalletCreationRepository by client.storage {
                override suspend fun insertNewCryptoAddresses(addressesData: WalletAddressesData, profile: UserProfile?): Long {
                    beforeWrite.complete(Unit)
                    awaitCancellation()
                }
            }
            val onboarding = client.onboarding(interruptedStorage)
            val preview = runCatching { onboarding.restore(recovery) }.exceptionOrNull() as ProfileMergeRequired

            coroutineScope {
                val operation = launch { onboarding.restore(recovery, preview.offer.token) }
                withTimeout(10_000) { beforeWrite.await() }
                operation.cancelAndJoin()
            }

            val attempt = checkNotNull(server.completedAttempt)
            assertTrue(preferences.all.values.contains(attempt))
            assertEquals(1, db.getWalletProfileDao().getWalletsCount())
            assertNull(db.getAddressDao().getAddressEntityByAddress(imported))

            recovery.addressData.entropy.fill(0)
            RestartInput(id, root, reserve, tx.txId, imported, incoming.mnemonicPhrase, attempt)
        }

        withDatabase { db ->
            val client = Client(db)
            client.activeWallet.restoreSelection()
            val recovery = derive(saved.phrase)

            assertEquals(WalletOnboarding.NextStep.Ready, client.onboarding().restore(recovery))

            val imported = checkNotNull(db.getAddressDao().getAddressEntityByAddress(saved.imported))
            assertEquals(2, db.getWalletProfileDao().getWalletsCount())
            assertEquals(saved.selected, client.activeWallet.activeWalletId)
            assertEquals(saved.root, db.getAddressDao().getGeneralAddressByWalletId(saved.selected))
            assertEquals(saved.imported, db.getAddressDao().getGeneralAddressByWalletId(imported.walletId))
            assertEquals(saved.reserve, client.reserve.get()?.address)
            assertEquals(BigInteger.TEN, db.getTransactionsDao().events(saved.transaction, saved.selected).single().amount)
            assertEquals(server.owner, client.profiles.getUserId())
            assertEquals(1, server.confirmations)
            assertEquals(1, server.resumptions)
            assertFalse(preferences.all.values.contains(saved.attempt))

            val cipher = db.getWalletProfileDao().getWalletCipherData(imported.walletId)
            val stored = crypto.decrypt(saved.imported, cipher.iv, cipher.cipherText)
            try {
                assertTrue(stored.contentEquals(recovery.addressData.entropy))
            } finally {
                stored.fill(0)
                recovery.addressData.entropy.fill(0)
            }
        }
    }

    private fun derive(phrase: String): RecoveryResult.Success.Import {
        val restored = tron.recoveryKeysAndAddressBySeedPhrase(phrase, (1..6).toList())
        val data = WalletGenerationMapper.toRecoveredAddressData(restored)

        return RecoveryResult.Success.Import(data, userId = null)
    }

    private suspend fun <T> withDatabase(block: suspend (AppDatabase) -> T): T {
        val database = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        return try {
            block(database)
        } finally {
            database.close()
        }
    }

    private fun installationSecret(): InstallationSecret {
        val isolatedAlias = "$name-installation"
        aliases.add(isolatedAlias)
        val isolatedContext = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int) = preferences
        }
        val isolatedCrypto = object : CryptoManager by crypto {
            override fun encrypt(alias: String, plainText: ByteArray) = crypto.encrypt(isolatedAlias, plainText)

            override fun decrypt(alias: String, iv: ByteArray, cipherText: ByteArray) =
                crypto.decrypt(isolatedAlias, iv, cipherText)
        }

        return InstallationSecret(isolatedContext, isolatedCrypto)
    }

    private inner class Client(db: AppDatabase) {
        private val addresses = AddressLocalRepositoryImpl(db.getAddressDao())
        val profiles = ProfileRepositoryImpl(db.getProfileDao())
        private val state = AppStateRepositoryImpl(db.getProfileDao(), db.getWalletProfileDao())
        val activeWallet = ActiveWalletManagerImpl(selections, db)
        private val tronClient = Tron(
            tron,
            Mockito.mock(TronAccountsApi::class.java),
            Mockito.mock(TronTransactionsApi::class.java),
            Mockito.mock(TronStakingApi::class.java),
            Mockito.mock(TronSmartContractApi::class.java),
            Mockito.mock(TronEstimateApi::class.java),
            Mockito.mock(TronHttpApi::class.java),
        )
        private val keys = PrivateKeyProviderImpl(addresses, WalletProfileLocalRepositoryImpl(db.getWalletProfileDao()), crypto, tronClient)
        val reserve = CentralAddressLocalRepositoryImpl(
            db.getCentralAddressDao(), ReserveKeyStorage(crypto, tron), addresses, keys, Dispatchers.IO,
        )
        val storage = WalletCreationRepositoryImpl(profiles, crypto, db, tron, walletApi, Dispatchers.IO)

        suspend fun onboarding(local: WalletCreationRepository = storage): WalletOnboarding {
            val pin = Mockito.mock(PinManager::class.java)
            Mockito.`when`(pin.hasPin()).thenReturn(true)
            val lock = AppLockManager(pin).apply { unlock() }

            val installation = InstallationEnrollmentStore(
                preferences, profiles, installationSecret(), { error("Test device token missing") }, Dispatchers.IO,
            )
            val enrollment = RestoreLocalProfile(
                installation, state, storage, profiles, addresses, reserve, server, WalletOwnershipProofs(tron, keys),
                { check(!lock.requiresUnlock()) }, UserAgreementPreferences(preferences, Dispatchers.IO),
                Dispatchers.IO, ProfileMergeAttempts(preferences),
            )

            val documentAccess = WalletDocumentAccess(activeWallet, lock)
            return WalletOnboarding(
                SaveOnboardingWallet(enrollment, local),
                activeWallet,
                ProfileRecoveryFile(Dispatchers.IO),
                documentAccess,
            )
        }
    }

    private class MergeServer : ProfileRestoreRepository {
        val owner = 42L
        private val offer = ProfileMergeOffer("test-consent", 1, requiresApproval = true, hasRecoveryFile = false)
        private var installation: String? = null
        private var credential: String? = null
        private var approvedRoots: List<String>? = null
        var completedAttempt: String? = null
            private set
        var confirmations = 0
            private set
        var resumptions = 0
            private set

        override suspend fun restore(
            profile: LocalProfileForRestore,
            sign: suspend (String, ByteArray) -> String,
        ): UserProfile {
            val roots = profile.wallets.map { it.general.address }
            for (root in roots) assertEquals(128, sign(root, "test ownership proof".encodeToByteArray()).length)
            val result = UserProfile(owner, profile.appId, deviceToken = profile.deviceToken, isActive = true)

            if (roots.size == 1) {
                installation = profile.appId
                credential = requireNotNull(profile.installationSecret)
                return result
            }

            assertEquals(installation, profile.appId)
            assertEquals(owner, profile.expectedUserId)
            assertTrue(profile.installationSecret == credential)

            val attempt = completedAttempt
            if (attempt != null) {
                assertNull(profile.mergeToken)
                assertEquals(attempt, profile.mergeAttemptId)
                assertEquals(approvedRoots, roots)
                resumptions++
                return result.copy(mergeAttemptId = attempt)
            }

            if (profile.mergeToken == null) throw ProfileMergeRequired(offer)
            assertEquals(offer.token, profile.mergeToken)
            confirmations++
            approvedRoots = roots
            completedAttempt = checkNotNull(profile.mergeAttemptId)

            return result.copy(mergeAttemptId = completedAttempt)
        }
    }

    private class RestartInput(
        val selected: Long,
        val root: String,
        val reserve: String,
        val transaction: String,
        val imported: String,
        val phrase: String,
        val attempt: String,
    )
}
