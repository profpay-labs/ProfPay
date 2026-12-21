package com.profpay.data.user.dto

import kotlinx.serialization.Serializable

@Serializable
class BackupCommandDto(
    val action: String,
    val id: String? = null,
    val publicKey: String? = null,
    val roots: List<String>? = null,
    val reserve: String? = null,
    val storage: String? = null,
)

@Serializable
data class BackupInfoDto(
    val id: String,
    val storage: String,
    val count: Int,
    val reserve: Boolean,
    val createdAt: Long,
    val revoked: Boolean,
)

@Serializable
data class BackupLoginDto(val id: String, val model: String? = null, val ip: String? = null, val at: Long)

@Serializable
data class BackupHistoryDto(val backups: List<BackupInfoDto>, val logins: List<BackupLoginDto>)
