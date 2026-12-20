package com.profpay.data.user.repository

import com.profpay.core.network.exception.safeApiCall
import com.profpay.data.user.api.UserApi
import com.profpay.data.user.dto.BackupCommand
import com.profpay.data.user.dto.DeviceStatus
import com.profpay.data.user.dto.DeviceStatusRequest
import com.profpay.data.user.dto.ProfileDeviceDecision
import com.profpay.data.user.dto.RecoveryFileRequest
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import javax.inject.Inject
import kotlinx.serialization.json.Json

class WalletDevicesRepository @Inject constructor(
    private val api: UserApi,
    private val profile: ProfileLocalRepository,
    private val json: Json,
) {
    suspend fun load(acknowledge: String? = null): DeviceStatus {
        val installation = profile.getAppId()
        val credential = checkNotNull(profile.getDeviceToken())
        val request = DeviceStatusRequest(installation, credential, acknowledge)

        return safeApiCall(json) { api.devices(request) }.getOrThrow()
    }

    suspend fun backups(command: BackupCommand) =
        safeApiCall(json) { api.backups(command) }.getOrThrow()

    suspend fun setRecoveryFile(code: String) =
        safeApiCall(json) { api.setRecoveryFile(RecoveryFileRequest(code)) }.getOrThrow()

    suspend fun decideDevice(id: String, approve: Boolean, mergeToken: String?) =
        safeApiCall(json) { api.decideDevice(ProfileDeviceDecision(id, approve, mergeToken)) }.getOrThrow()
}
