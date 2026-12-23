package com.profpay.data.aml.service

data class AutomaticAmlNotice(
    val key: String,
    val txId: String,
    val address: String,
    val token: String,
    val ready: Boolean,
)
