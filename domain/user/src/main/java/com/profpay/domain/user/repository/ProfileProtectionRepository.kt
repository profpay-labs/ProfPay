package com.profpay.domain.user.repository

import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.ProfileProtectionStatus

interface ProfileProtectionRepository {
    suspend fun load(access: ProfileDeviceAccess, acknowledge: String? = null): DeviceStatus

    suspend fun setRecoveryFile(access: ProfileDeviceAccess, code: String): ProfileProtectionStatus

    suspend fun decideDevice(
        access: ProfileDeviceAccess,
        id: String,
        approve: Boolean,
        mergeToken: String?,
    ): ProfileProtectionStatus

    suspend fun listBackups(): BackupHistory

    suspend fun registerBackup(registration: BackupRegistration): BackupHistory

    suspend fun revokeBackup(id: String): BackupHistory
}

class ProfileDeviceAccess(val wallet: String, val isCurrent: () -> Boolean)
