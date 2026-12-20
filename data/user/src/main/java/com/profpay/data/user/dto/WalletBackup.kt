package com.profpay.data.user.dto

import kotlinx.serialization.Serializable

@Serializable
class BackupCommand(
    val action: String,
    val id: String? = null,
    val publicKey: String? = null,
    val roots: List<String>? = null,
    val reserve: String? = null,
    val storage: String? = null,
)

@Serializable
data class BackupInfo(
    val id: String,
    val storage: String,
    val count: Int,
    val reserve: Boolean,
    val createdAt: Long,
    val revoked: Boolean,
)

@Serializable
data class BackupLogin(val id: String, val model: String? = null, val ip: String? = null, val at: Long)

@Serializable
data class BackupHistory(val backups: List<BackupInfo>, val logins: List<BackupLogin>)
