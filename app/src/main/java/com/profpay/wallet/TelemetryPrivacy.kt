package com.profpay.wallet

import io.sentry.SentryBaseEvent
import io.sentry.SentryOptions

internal fun SentryOptions.protectWalletTelemetry() {
    isSendDefaultPii = false
    maxRequestBodySize = SentryOptions.RequestSize.NONE

    beforeSend = SentryOptions.BeforeSendCallback { event, _ ->
        event.removeWalletContext()
        event.exceptions?.forEach { exception ->
            exception.value = null
        }
        event
    }

    beforeSendTransaction = SentryOptions.BeforeSendTransactionCallback { transaction, _ ->
        transaction.removeWalletContext()
        // HTTP-спаны могут содержать адрес операции и параметры запроса в описании.
        transaction.spans.removeAll { it.op == "http" || it.op.startsWith("http.") }
        transaction.spans.forEach { it.data = emptyMap() }
        transaction
    }
}

private fun SentryBaseEvent.removeWalletContext() {
    request = null
    user = null
    extras = null
    breadcrumbs = null
}
