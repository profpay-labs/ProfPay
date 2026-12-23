package com.profpay.data.transfer.service

data class IncomingTransferPush(
    val txId: String,
    val targetAddress: String,
    val from: String,
    val to: String,
    val amount: String,
    val token: String,
    val systemTrx: Boolean,
    val blockTimestamp: Long,
    val eventKey: String?,
)

data class IncomingTransferNotice(
    val key: String,
    val sender: String,
    val token: String,
    val amount: String,
    val systemTrx: Boolean,
)
