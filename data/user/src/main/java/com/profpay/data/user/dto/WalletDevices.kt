package com.profpay.data.user.dto

import kotlinx.serialization.Serializable

@Serializable
class DeviceStatusRequest(val appId: String, val deviceToken: String, val acknowledge: String?)

@Serializable
data class DeviceStatusDto(
    val wallet: String,
    val devices: List<LinkedDeviceDto>,
    val alerts: List<LoginAlertDto>,
    val protection: ProfileProtectionStatusDto = ProfileProtectionStatusDto(enabled = false, hasRecoveryFile = false),
    val pendingDevices: List<PendingProfileDeviceDto> = emptyList(),
    val previousDevices: List<LinkedDeviceDto> = emptyList(),
)

@Serializable
data class ProfileProtectionStatusDto(val enabled: Boolean, val hasRecoveryFile: Boolean, val merged: Boolean = false)

@Serializable
data class PendingProfileDeviceDto(
    val id: String,
    val model: String? = null,
    val ip: String? = null,
    val country: String? = null,
    val city: String? = null,
    val createdAt: Long,
    val mergeToken: String? = null,
    val mergeTarget: String? = null,
)

@Serializable
data class RecoveryFileRequest(val recoveryCode: String)

@Serializable
data class ProfileDeviceDecision(val id: String, val approve: Boolean, val mergeToken: String? = null)

@Serializable
data class LinkedDeviceDto(
    val model: String? = null,
    val current: Boolean,
    val linkedAt: Long,
    val lastSeen: Long,
    val id: Long? = null,
    val ip: String? = null,
    val country: String? = null,
    val city: String? = null,
    val loginAt: Long? = null,
)

@Serializable
data class LoginAlertDto(
    val id: String,
    val model: String? = null,
    val at: Long,
    val wallet: String,
    val deviceId: Long? = null,
    val ip: String? = null,
    val country: String? = null,
    val city: String? = null,
)
