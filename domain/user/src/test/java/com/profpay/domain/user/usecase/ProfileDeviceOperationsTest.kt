package com.profpay.domain.user.usecase

import com.profpay.domain.user.exception.ProfileDeviceAccessDenied
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.model.ProfileProtectionStatus
import com.profpay.domain.user.repository.ProfileDeviceAccess
import com.profpay.domain.user.repository.ProfileProtectionRepository
import java.io.IOException
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileDeviceOperationsTest {
    private val request = PendingProfileDevice("new-device", createdAt = 3)
    private val status = DeviceStatus(
        wallet = "fixture-wallet",
        devices = listOf(LinkedDevice(current = true, linkedAt = 1, lastSeen = 2)),
        alerts = emptyList(),
        pendingDevices = listOf(request),
    )
    private var current = true
    private var decisions = 0
    private var loads = 0
    private var registrations = 0
    private var reply = status
    private var failure: Exception? = null

    private val repository = object : ProfileProtectionRepository {
        override suspend fun load(access: ProfileDeviceAccess, acknowledge: String?): DeviceStatus {
            check(access.isCurrent() && access.wallet == status.wallet)
            loads++
            return reply
        }

        override suspend fun decideDevice(
            access: ProfileDeviceAccess,
            id: String,
            approve: Boolean,
            mergeToken: String?,
        ): ProfileProtectionStatus {
            check(access.isCurrent() && access.wallet == status.wallet)
            check(id == request.id && !approve)
            decisions++
            failure?.let { throw it }

            return reply.protection
        }

        override suspend fun setRecoveryFile(access: ProfileDeviceAccess, code: String): ProfileProtectionStatus {
            registrations++
            error("Unexpected registration")
        }

        override suspend fun listBackups(): BackupHistory = error("Unexpected backup listing")
        override suspend fun registerBackup(registration: BackupRegistration): BackupHistory = error("Unexpected backup")
        override suspend fun revokeBackup(id: String): BackupHistory = error("Unexpected backup revocation")
    }

    private val operations = ProfileDeviceOperations(repository) { walletId, isCurrent ->
        check(walletId == 1L)
        ProfileDeviceAccess(status.wallet, isCurrent)
    }
    private val session = ProfileDeviceOperations.Session(1, emptyFlow()) { current }

    @Test
    fun lostDenialResponseRefreshesWithoutRepeatingOrClaimingSuccess() = runBlocking {
        failure = IOException("fixture timeout")
        reply = status.copy(pendingDevices = emptyList())

        val outcome = operations.decide(session, status, request, approve = false)

        assertEquals(reply, outcome.status)
        assertFalse(outcome.confirmed)
        assertTrue(outcome.refreshed)
        assertFalse(operations.canDecide(outcome.status, request, approve = false))
        assertEquals(1, decisions)
        assertEquals(1, loads)
    }

    @Test
    fun aDefinitiveAccessDenialDoesNotReconcileAsAnUnknownOutcome() = runBlocking {
        failure = ProfileDeviceAccessDenied.TrustedDeviceRequired

        val thrown = runCatching { operations.decide(session, status, request, approve = false) }.exceptionOrNull()

        assertSame(failure, thrown)
        assertEquals(1, decisions)
        assertEquals(0, loads)
    }

    @Test
    fun aSessionChangeWhileSavingAFileDoesNotRegisterIt() = runBlocking {
        val thrown = runCatching {
            operations.register(session, status) {
                current = false
                "fixture-code"
            }
        }.exceptionOrNull()

        assertTrue(thrown is ProfileDeviceOperations.SessionEnded)
        assertEquals(0, registrations)
        assertEquals(0, loads)
    }
}
