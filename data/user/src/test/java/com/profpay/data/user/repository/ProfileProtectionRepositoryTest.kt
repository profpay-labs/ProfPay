package com.profpay.data.user.repository

import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.data.user.api.UserApi
import com.profpay.data.user.dto.BackupCommandDto
import com.profpay.data.user.dto.BackupHistoryDto
import com.profpay.data.user.dto.DeviceStatusDto
import com.profpay.data.user.dto.DeviceStatusRequest
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.model.BackupLogin
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.domain.user.model.LoginAlert
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.model.ProfileProtectionStatus
import com.profpay.domain.user.repository.ProfileDeviceAccess
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Response

class ProfileProtectionRepositoryTest {
    private val api = mockk<UserApi>()
    private val profile = mockk<ProfileLocalRepository>()
    private val repository = ProfileProtectionRepositoryImpl(api, profile, Json)

    @Test
    fun deviceStatusPreservesCurrentPreviousAndPendingInstallations() = runTest {
        coEvery { profile.getAppId() } returns "installation"
        coEvery { profile.getDeviceToken() } returns "device-token"
        val response = Json.decodeFromString<DeviceStatusDto>(
            """
            {
                "wallet":"root",
                "devices":[{"id":7,"current":true,"model":"Pixel","linkedAt":10,"lastSeen":20,
                            "ip":"192.0.2.1","city":"Berlin","country":"DE","loginAt":12}],
                "previousDevices":[{"id":6,"current":false,"linkedAt":1,"lastSeen":2}],
                "alerts":[{"id":"alert","at":12,"wallet":"root","deviceId":7,
                           "model":"Pixel","ip":"192.0.2.1","city":"Berlin","country":"DE"}],
                "pendingDevices":[{"id":"pending","createdAt":13,"mergeToken":"merge","mergeTarget":"target",
                                   "model":"Other","ip":"192.0.2.2","city":"Paris","country":"FR"}],
                "protection":{"enabled":true,"hasRecoveryFile":true,"merged":true}
            }
            """.trimIndent(),
        )
        val request = slot<DeviceStatusRequest>()
        val authorization = slot<WalletRequestAuthorization>()
        coEvery { api.devices(capture(request), capture(authorization)) } returns Response.success(response)

        val access = ProfileDeviceAccess("root") { true }
        val status = repository.load(access, acknowledge = "previous")

        assertEquals(access.wallet, authorization.captured.address)
        assertEquals(access.isCurrent, authorization.captured.isCurrent)
        assertEquals("installation", request.captured.appId)
        assertEquals("device-token", request.captured.deviceToken)
        assertEquals("previous", request.captured.acknowledge)
        assertEquals("root", status.wallet)
        assertEquals(
            LinkedDevice("Pixel", true, 10, 20, 7, "192.0.2.1", "DE", "Berlin", 12),
            status.devices.single(),
        )
        assertEquals(LinkedDevice(current = false, linkedAt = 1, lastSeen = 2, id = 6), status.previousDevices.single())
        assertEquals(LoginAlert("alert", "Pixel", 12, "root", 7, "192.0.2.1", "DE", "Berlin"), status.alerts.single())
        assertEquals(
            PendingProfileDevice("pending", "Other", "192.0.2.2", "FR", "Paris", 13, "merge", "target"),
            status.pendingDevices.single(),
        )
        assertEquals(ProfileProtectionStatus(enabled = true, hasRecoveryFile = true, merged = true), status.protection)
    }

    @Test
    fun backupCommandsPreserveTheWireFormatAndReturnTheHistory() = runTest {
        val response = Json.decodeFromString<BackupHistoryDto>(
            """
            {
                "backups":[{"id":"copy","storage":"DRIVE","count":2,"reserve":true,"createdAt":10,"revoked":true}],
                "logins":[{"id":"login","model":"Pixel","ip":"192.0.2.1","at":20}]
            }
            """.trimIndent(),
        )
        val requests = mutableListOf<BackupCommandDto>()
        coEvery { api.backups(capture(requests)) } returns Response.success(response)
        val registration = BackupRegistration("copy", "public", listOf("root"), "reserve", drive = true)

        val history = repository.listBackups()
        assertEquals(history, repository.registerBackup(registration))
        assertEquals(history, repository.registerBackup(registration.copy(drive = false)))
        assertEquals(history, repository.revokeBackup("copy"))

        val expected = listOf(
            """{"action":"LIST"}""",
            """{"action":"REGISTER","id":"copy","publicKey":"public","roots":["root"],"reserve":"reserve","storage":"DRIVE"}""",
            """{"action":"REGISTER","id":"copy","publicKey":"public","roots":["root"],"reserve":"reserve","storage":"FILE"}""",
            """{"action":"REVOKE","id":"copy"}""",
        )
        val actual = requests.map { Json.parseToJsonElement(Json.encodeToString(it)) }
        assertEquals(expected.map(Json::parseToJsonElement), actual)
        assertEquals(BackupInfo("copy", "DRIVE", 2, true, 10, true), history.backups.single())
        assertEquals(BackupLogin("login", "Pixel", "192.0.2.1", 20), history.logins.single())
    }
}
