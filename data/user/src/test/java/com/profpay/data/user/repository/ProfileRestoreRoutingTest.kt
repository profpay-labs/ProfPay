package com.profpay.data.user.repository

import com.profpay.core.network.exception.ApiException
import com.profpay.data.user.api.PublicUserApi
import com.profpay.data.user.dto.MergeOfferDto
import com.profpay.data.user.dto.ProfileChallengeResponse
import com.profpay.data.user.dto.ProfileRestoreRequest
import com.profpay.data.user.dto.ProfileRestoreResponse
import com.profpay.domain.user.repository.AddressForRestore
import com.profpay.domain.user.repository.BackupAccessDenied
import com.profpay.domain.user.repository.BackupProof
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.WalletForRestore
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.util.UUID

class ProfileRestoreRoutingTest {
    private val api = mockk<PublicUserApi>()
    private val repository = ProfileRestoreRepositoryImpl(api, Json)
    private val installation = "local:${UUID.randomUUID()}"
    private val profile = LocalProfileForRestore(
        appId = installation,
        deviceToken = UUID.randomUUID().toString(),
        wallets = listOf(WalletForRestore(AddressForRestore("root", "public"), emptyList())),
        central = null,
        enrollment = true,
        consentAccepted = true,
        expectedUserId = null,
    )

    init {
        coEvery { api.requestProfileChallenge(any()) } returns Response.success(
            ProfileChallengeResponse(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
        )
    }

    @Test
    fun walletBackupRequiresExplicitServerConfirmationAndNeverUsesThePrivateRoute() = runTest {
        val current = UUID.randomUUID().toString()
        val id = UUID.randomUUID().toString()
        val proof = BackupProof(id) { it.size.toString() }
        val pending = profile.copy(appId = current, expectedUserId = 7L, backup = proof)
        val requests = mutableListOf<ProfileRestoreRequest>()
        coEvery { api.restoreBackup(capture(requests)) } returns Response.success(ProfileRestoreResponse(7, current)) andThen
            Response.success(ProfileRestoreResponse(7, current, backupId = id))

        val unsupported = runCatching { repository.restore(pending) { _, _ -> UUID.randomUUID().toString() } }
        assertTrue(unsupported.exceptionOrNull() is IllegalStateException)
        val invalid = runCatching {
            repository.restore(pending.copy(appId = installation)) { _, _ -> UUID.randomUUID().toString() }
        }
        assertTrue(invalid.exceptionOrNull() is IllegalArgumentException)

        val restored = repository.restore(pending) { _, _ -> UUID.randomUUID().toString() }
        val payload = Json.parseToJsonElement(requests.last().payload).jsonObject

        assertEquals(7L, restored.userId)
        assertEquals(id, payload.getValue("backupId").jsonPrimitive.content)
        assertTrue(requests.last().backupSignature != null)
        coVerify(exactly = 0) { api.enroll(any()) }
        coVerify(exactly = 0) { api.enrollLocal(any()) }
    }

    @Test
    fun onlyAConfirmedRevocationIsReportedAsRevoked() = runTest {
        val pending = profile.copy(
            appId = UUID.randomUUID().toString(),
            expectedUserId = 7L,
            backup = BackupProof(UUID.randomUUID().toString()) { it.size.toString() },
        )

        suspend fun refusal(status: Int, code: String): Throwable {
            val body = """{"code":"$code","message":"Access denied"}""".toResponseBody()
            coEvery { api.restoreBackup(any()) } returns Response.error(status, body)

            val result = runCatching { repository.restore(pending) { _, _ -> UUID.randomUUID().toString() } }

            return checkNotNull(result.exceptionOrNull())
        }

        val revoked = refusal(403, "WALLET_BACKUP_REVOKED") as BackupAccessDenied
        val legacy = refusal(403, "WALLET_BACKUP_DENIED") as BackupAccessDenied

        assertTrue(revoked.revocationConfirmed)
        assertFalse(legacy.revocationConfirmed)
        assertTrue(refusal(403, "INSTALLATION_DENIED") is ApiException)
        assertTrue(refusal(500, "WALLET_BACKUP_REVOKED") is ApiException)
        coVerify(exactly = 0) { api.enroll(any()) }
    }

    @Test
    fun resumedBackupMergeRequiresAnAcknowledgementOfTheSameAttemptAndOwner() = runTest {
        val app = UUID.randomUUID().toString()
        val attempt = UUID.randomUUID().toString()
        val backupId = UUID.randomUUID().toString()
        val pending = profile.copy(
            appId = app,
            expectedUserId = 7L,
            backup = BackupProof(backupId) { "test-proof" },
            mergeAttemptId = attempt,
        )
        val accepted = ProfileRestoreResponse(7, app, backupId = backupId, mergeAttemptId = attempt)
        val requests = mutableListOf<ProfileRestoreRequest>()
        coEvery { api.restoreBackup(capture(requests)) } returnsMany listOf(
            Response.success(accepted.copy(mergeAttemptId = UUID.randomUUID().toString())),
            Response.success(accepted.copy(appId = UUID.randomUUID().toString())),
            Response.success(accepted.copy(userId = 8L)),
            Response.success(accepted),
        )

        repeat(3) {
            val result = runCatching { repository.restore(pending) { _, _ -> "test-proof" } }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
        }

        val restored = repository.restore(pending) { _, _ -> "test-proof" }
        val payload = Json.parseToJsonElement(requests.last().payload).jsonObject

        assertEquals(attempt, payload.getValue("mergeAttemptId").jsonPrimitive.content)
        assertEquals(attempt, restored.mergeAttemptId)
        assertEquals(app, restored.appId)
        assertEquals(7L, restored.userId)
        coVerify(exactly = 0) { api.enroll(any()) }
    }

    @Test
    fun bothLocalRoutesStaySeparateFromPushEnrollment() = runTest {
        val result = Response.success(ProfileRestoreResponse(7, installation))
        coEvery { api.enrollLocal(any()) } returns result
        coEvery { api.restoreLocal(any()) } returns result

        for (enrolling in listOf(true, false)) {
            val user = repository.restore(profile.copy(enrollment = enrolling)) { _, _ -> UUID.randomUUID().toString() }
            assertEquals(installation, user.appId)
        }

        coVerify(exactly = 1) { api.enrollLocal(any()) }
        coVerify(exactly = 1) { api.restoreLocal(any()) }
        coVerify(exactly = 0) { api.enroll(any()) }
        coVerify(exactly = 0) { api.restoreProfile(any()) }
    }

    @Test
    fun onlyExplicitConsentIncludesTheOfferInTheSignedPayload() = runTest {
        val current = UUID.randomUUID().toString()
        val wallet = WalletForRestore(AddressForRestore("imported", "public"), emptyList())
        val pending = profile.copy(appId = current, expectedUserId = 7L, wallets = profile.wallets + wallet)
        val offer = MergeOfferDto(UUID.randomUUID().toString(), 1, false, false)
        val preview = ProfileRestoreResponse(admission = "MergeRequired", merge = offer)
        val requests = mutableListOf<ProfileRestoreRequest>()
        coEvery { api.enroll(capture(requests)) } returns Response.success(preview) andThen
            Response.success(ProfileRestoreResponse(7, current))

        val result = runCatching { repository.restore(pending) { _, _ -> UUID.randomUUID().toString() } }
        val required = result.exceptionOrNull() as ProfileMergeRequired
        assertEquals(offer.token, required.offer.token)
        assertTrue("mergeToken" !in Json.parseToJsonElement(requests.single().payload).jsonObject)

        val confirmed = pending.copy(mergeToken = required.offer.token)
        val user = repository.restore(confirmed) { _, _ -> UUID.randomUUID().toString() }
        val payload = Json.parseToJsonElement(requests.last().payload).jsonObject

        assertEquals(7L, user.userId)
        assertEquals(offer.token, payload.getValue("mergeToken").jsonPrimitive.content)
        assertEquals(setOf("root", "imported"), requests.last().signatures.keys)
        assertEquals(2, requests.size)
    }

    @Test
    fun differentOwnerOrInstallationCannotFinishAMerge() = runTest {
        val current = UUID.randomUUID().toString()
        val wallet = WalletForRestore(AddressForRestore("imported", "public"), emptyList())
        val pending = profile.copy(
            appId = current, expectedUserId = 7L, wallets = profile.wallets + wallet,
            mergeToken = UUID.randomUUID().toString(),
        )
        coEvery { api.enroll(any()) } returns Response.success(ProfileRestoreResponse(8L, current)) andThen
            Response.success(ProfileRestoreResponse(7L, UUID.randomUUID().toString()))

        repeat(2) {
            val result = runCatching { repository.restore(pending) { _, _ -> UUID.randomUUID().toString() } }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
        }
    }

    @Test
    fun wrongInstallationNeverReplacesTheLocalIdentity() = runTest {
        val wrong = ProfileRestoreResponse(7, UUID.randomUUID().toString())
        coEvery { api.enrollLocal(any()) } returns Response.success(wrong)

        val failure = runCatching { repository.restore(profile) { _, _ -> UUID.randomUUID().toString() } }
        assertTrue(failure.exceptionOrNull() is IllegalStateException)
    }
}
