package com.profpay.domain.user.repository

import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.ProfileProtectionStatus

interface ProfileProtectionRepository {
    suspend fun load(acknowledge: String? = null): DeviceStatus

    suspend fun setRecoveryFile(code: String): ProfileProtectionStatus

    suspend fun decideDevice(id: String, approve: Boolean, mergeToken: String?): ProfileProtectionStatus

    suspend fun listBackups(): BackupHistory

    suspend fun registerBackup(registration: BackupRegistration): BackupHistory

    suspend fun revokeBackup(id: String): BackupHistory
}
