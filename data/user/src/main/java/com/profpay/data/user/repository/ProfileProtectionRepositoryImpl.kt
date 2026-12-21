package com.profpay.data.user.repository

import com.profpay.core.network.exception.safeApiCall
import com.profpay.data.user.api.UserApi
import com.profpay.data.user.dto.BackupCommandDto
import com.profpay.data.user.dto.DeviceStatusRequest
import com.profpay.data.user.dto.ProfileDeviceDecision
import com.profpay.data.user.dto.RecoveryFileRequest
import com.profpay.data.user.mapper.toDomain
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import javax.inject.Inject
import kotlinx.serialization.json.Json

internal class ProfileProtectionRepositoryImpl @Inject constructor(
    private val api: UserApi,
    private val profile: ProfileLocalRepository,
    private val json: Json,
) : ProfileProtectionRepository {
    override suspend fun load(acknowledge: String?): DeviceStatus {
        val installation = profile.getAppId()
        val credential = checkNotNull(profile.getDeviceToken())
        val request = DeviceStatusRequest(installation, credential, acknowledge)

        return safeApiCall(json) { api.devices(request) }.getOrThrow().toDomain()
    }

    override suspend fun setRecoveryFile(code: String) =
        safeApiCall(json) { api.setRecoveryFile(RecoveryFileRequest(code)) }.getOrThrow().toDomain()

    override suspend fun decideDevice(id: String, approve: Boolean, mergeToken: String?) =
        safeApiCall(json) { api.decideDevice(ProfileDeviceDecision(id, approve, mergeToken)) }.getOrThrow().toDomain()

    override suspend fun listBackups() = backups(BackupCommandDto("LIST"))

    override suspend fun registerBackup(registration: BackupRegistration): BackupHistory {
        val command = BackupCommandDto(
            action = "REGISTER",
            id = registration.id,
            publicKey = registration.publicKey,
            roots = registration.roots,
            reserve = registration.reserve,
            storage = if (registration.drive) "DRIVE" else "FILE",
        )

        return backups(command)
    }

    override suspend fun revokeBackup(id: String) = backups(BackupCommandDto("REVOKE", id))

    private suspend fun backups(command: BackupCommandDto) =
        safeApiCall(json) { api.backups(command) }.getOrThrow().toDomain()
}
