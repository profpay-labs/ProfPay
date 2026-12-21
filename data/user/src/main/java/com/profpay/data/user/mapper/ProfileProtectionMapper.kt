package com.profpay.data.user.mapper

import com.profpay.data.user.dto.BackupHistoryDto
import com.profpay.data.user.dto.BackupInfoDto
import com.profpay.data.user.dto.BackupLoginDto
import com.profpay.data.user.dto.DeviceStatusDto
import com.profpay.data.user.dto.LinkedDeviceDto
import com.profpay.data.user.dto.LoginAlertDto
import com.profpay.data.user.dto.PendingProfileDeviceDto
import com.profpay.data.user.dto.ProfileProtectionStatusDto
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.model.BackupLogin
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.domain.user.model.LoginAlert
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.model.ProfileProtectionStatus

internal fun DeviceStatusDto.toDomain() = DeviceStatus(
    wallet = wallet,
    devices = devices.map(LinkedDeviceDto::toDomain),
    alerts = alerts.map(LoginAlertDto::toDomain),
    protection = protection.toDomain(),
    pendingDevices = pendingDevices.map(PendingProfileDeviceDto::toDomain),
    previousDevices = previousDevices.map(LinkedDeviceDto::toDomain),
)

internal fun ProfileProtectionStatusDto.toDomain() = ProfileProtectionStatus(
    enabled = enabled,
    hasRecoveryFile = hasRecoveryFile,
    merged = merged,
)

private fun LinkedDeviceDto.toDomain() = LinkedDevice(
    model = model,
    current = current,
    linkedAt = linkedAt,
    lastSeen = lastSeen,
    id = id,
    ip = ip,
    country = country,
    city = city,
    loginAt = loginAt,
)

private fun LoginAlertDto.toDomain() = LoginAlert(
    id = id,
    model = model,
    at = at,
    wallet = wallet,
    deviceId = deviceId,
    ip = ip,
    country = country,
    city = city,
)

private fun PendingProfileDeviceDto.toDomain() = PendingProfileDevice(
    id = id,
    model = model,
    ip = ip,
    country = country,
    city = city,
    createdAt = createdAt,
    mergeToken = mergeToken,
    mergeTarget = mergeTarget,
)

internal fun BackupHistoryDto.toDomain() = BackupHistory(
    backups = backups.map(BackupInfoDto::toDomain),
    logins = logins.map(BackupLoginDto::toDomain),
)

private fun BackupInfoDto.toDomain() = BackupInfo(
    id = id,
    storage = storage,
    count = count,
    reserve = reserve,
    createdAt = createdAt,
    revoked = revoked,
)

private fun BackupLoginDto.toDomain() = BackupLogin(
    id = id,
    model = model,
    ip = ip,
    at = at,
)
