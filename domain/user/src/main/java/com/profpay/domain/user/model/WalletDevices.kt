package com.profpay.domain.user.model

data class DeviceStatus(
    val wallet: String,
    val devices: List<LinkedDevice>,
    val alerts: List<LoginAlert>,
    val protection: ProfileProtectionStatus = ProfileProtectionStatus(enabled = false, hasRecoveryFile = false),
    val pendingDevices: List<PendingProfileDevice> = emptyList(),
    val previousDevices: List<LinkedDevice> = emptyList(),
)

data class ProfileProtectionStatus(val enabled: Boolean, val hasRecoveryFile: Boolean, val merged: Boolean = false)

data class PendingProfileDevice(
    val id: String,
    val model: String? = null,
    val ip: String? = null,
    val country: String? = null,
    val city: String? = null,
    val createdAt: Long,
    val mergeToken: String? = null,
    val mergeTarget: String? = null,
)

data class LinkedDevice(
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

data class LoginAlert(
    val id: String,
    val model: String? = null,
    val at: Long,
    val wallet: String,
    val deviceId: Long? = null,
    val ip: String? = null,
    val country: String? = null,
    val city: String? = null,
)
