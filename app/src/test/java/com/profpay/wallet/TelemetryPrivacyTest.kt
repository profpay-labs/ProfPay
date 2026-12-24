package com.profpay.wallet

import io.sentry.Breadcrumb
import io.sentry.Hint
import io.sentry.SentryEvent
import io.sentry.SentryOptions
import io.sentry.protocol.Request
import io.sentry.protocol.SentryException
import io.sentry.protocol.User
import java.io.StringWriter
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TelemetryPrivacyTest {
    @Test
    fun crashKeepsItsTypeButDropsWalletPayloadsBeforeSerialization() {
        val marker = "synthetic-wallet-payload"
        val options = SentryOptions().apply { protectWalletTelemetry() }
        val event = SentryEvent().apply {
            request = Request().apply {
                url = "https://example.invalid/$marker"
                headers = mapOf("Authorization" to marker)
                data = marker
            }
            user = User().apply { id = marker }
            setExtra("wallet", marker)
            addBreadcrumb(Breadcrumb().apply { message = marker })
            exceptions = listOf(SentryException().apply {
                type = "WalletOperationException"
                value = marker
            })
        }

        val beforeSend = checkNotNull(options.beforeSend)
        val scrubbed = checkNotNull(beforeSend.execute(event, Hint()))
        val serialized = StringWriter().apply { options.serializer.serialize(scrubbed, this) }.toString()

        assertTrue(serialized.contains("WalletOperationException"))
        assertFalse(serialized.contains(marker))
    }
}
