package com.profpay.wallet.notification

import android.content.Intent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class PushEventMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun map(intent: Intent): PushEvent? {
        // Pushy не копирует вложенные объекты в строковые extras. В __json есть и они, и числовые ID.
        val payload = intent.getStringExtra("__json")?.let { json.parseToJsonElement(it).jsonObject }

        fun field(name: String): String? = when (val value = payload?.get(name)) {
            null -> intent.getStringExtra(name)
            JsonNull -> null
            is JsonPrimitive -> value.content
            else -> value.toString()
        }

        field("walletLoginId")?.let { id ->
            require(id.length == 36 && java.util.UUID.fromString(id).toString() == id)

            return PushEvent.WalletLogin(id)
        }

        if (payload?.get("newTransactionMessage") == JsonNull) {
            throw IllegalArgumentException("Пустые данные перевода")
        }

        field("newTransactionMessage")?.let {
            return json.decodeFromString<PushEvent.NewTransaction>(it)
                .copy(eventKey = field("transferEventKey"))
        }

        field("transferSuccessfullyMessage")?.let {
            return json.decodeFromString<PushEvent.TransferSuccess>(it)
                .copy(recipient = field("receiverAddress"))
        }

        field("transferErrorMessage")?.let {
            return json.decodeFromString<PushEvent.TransferError>(it)
        }

        field("amlPaymentSuccessfullyMessage")?.let {
            return json.decodeFromString<PushEvent.AmlPaymentSuccess>(it)
        }

        field("amlPaymentErrorMessage")?.let {
            return json.decodeFromString<PushEvent.AmlPaymentError>(it)
        }

        field("pushyDeployContractSuccessfullyMessage")?.let {
            return json.decodeFromString<PushEvent.DeployContractSuccess>(it)
        }

        val notificationId = (field("notificationId") ?: field("_pushyId"))?.takeIf { it.length in 1..64 }

        if (field("pushyDeployContractErrorMessage") != null) {
            return PushEvent.DeployContractError(notificationId)
        }

        field("dealId")?.let {
            val id = it.toLong()
            require(id > 0)

            val status = requireNotNull(field("action") ?: field("status"))

            return PushEvent.DealUpdate(id, status, notificationId)
        }

        field("operationId")?.let {
            val id = it.toLong()
            require(id > 0)

            return PushEvent.OperationError(
                id = id,
                type = requireNotNull(field("operationType")),
                txId = field("txId")?.takeIf { hash -> hash.matches(TRANSACTION_HASH) },
                commission = field("purpose") == "COMMISSION",
                amlStatus = field("amlStatus"),
            )
        }

        return null
    }

    private companion object {
        val TRANSACTION_HASH = Regex("[a-fA-F0-9]{64}")
    }
}
