package com.profpay.domain.user.model

data class BackupInfo(
    val id: String,
    val storage: String,
    val count: Int,
    val reserve: Boolean,
    val createdAt: Long,
    val revoked: Boolean,
)

data class BackupLogin(val id: String, val model: String? = null, val ip: String? = null, val at: Long)

data class BackupHistory(val backups: List<BackupInfo>, val logins: List<BackupLogin>)
