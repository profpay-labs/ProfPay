package com.profpay.domain.user.model

data class BackupRegistration(
    val id: String,
    val publicKey: String,
    val roots: List<String>,
    val reserve: String?,
    val drive: Boolean,
)
