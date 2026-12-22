package com.profpay.wallet.notification

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

sealed interface PushEvent {
    data class WalletLogin(val id: String) : PushEvent

    @Serializable
    data class AmlPaymentSuccess(
        @SerialName("txid")
        val transactionId: String,
        val address: String? = null,
        val token: String? = null,
    ) : PushEvent

    @Serializable
    data class AmlPaymentError(
        @SerialName("txid")
        val transactionId: String,
    ) : PushEvent

    @Serializable
    data class TransferError(
        @SerialName("address")
        val senderAddress: String,
        @SerialName("amount")
        val amount: Long,
        @SerialName("trs_type")
        val transactionType: String,
        @SerialName("tx_id")
        val transactionId: String,
    ) : PushEvent

    @Serializable
    data class TransferSuccess(
        @SerialName("txid")
        val txid: String,
        @SerialName("sender_address")
        val senderAddress: String,
        @SerialName("amount")
        val amount: Long,
        @SerialName("transaction_type")
        val transactionType: String,
        @Transient val recipient: String? = null,
    ) : PushEvent

    data class DeployContractError(val notificationId: String?) : PushEvent

    data class DealUpdate(val id: Long, val status: String, val notificationId: String?) : PushEvent

    data class OperationError(
        val id: Long,
        val type: String,
        val txId: String?,
        val commission: Boolean,
        val amlStatus: String? = null,
    ) : PushEvent

    @Serializable
    data class DeployContractSuccess(val contractAddress: String, val address: String) : PushEvent

    @Serializable
    data class NewTransaction(
        val txid: String,
        @SerialName("target_address") val targetAddress: String,
        val from: String,
        val to: String,
        val amount: String,
        val token: TransactionToken,
        val type: RestTransactionType,
        @SerialName("block_timestamp") val blockTimestamp: Long,
        @Transient val eventKey: String? = null,
    ) : PushEvent
}

@Serializable
enum class TransactionToken(val symbol: String) {
    TRX("TRX"),
    USDT("USDT");
}

@Serializable
enum class RestTransactionType(val type: String) {
    DEFAULT("DEFAULT"),
    CENTRAL("CENTRAL");
}
