package com.profpay.wallet.notification

import android.content.Intent
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.SerializationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class WalletNoticeTest {
    private fun event(vararg fields: Pair<String, String>): PushEvent {
        val extras = fields.toMap()
        val intent = mockk<Intent>()
        every { intent.getStringExtra(any()) } answers { extras[firstArg<String>()] }

        return requireNotNull(PushEventMapper().map(intent))
    }

    @Test
    fun loginPushUsesOnlyTheServerEventId() {
        val id = java.util.UUID.randomUUID().toString()
        val push = event("__json" to """{"walletLoginId":"$id","title":"ignored"}""")

        assertEquals(PushEvent.WalletLogin(id), push)
        assertThrows(IllegalArgumentException::class.java) { event("walletLoginId" to "invalid") }
    }

    @Test
    fun rendersSmallUsdtAmountsAndAbbreviatesAddresses() {
        val transfer = event(
            "transferSuccessfullyMessage" to
                """{"txid":"tx","amount":1,"sender_address":"sender","transaction_type":"USDT_TRC20","more":true}""",
        ) as PushEvent.TransferSuccess

        val notice = transfer.copy(recipient = "TR1234567890123456789").notice()

        assertEquals("Отправлено 0,000001 USDT", notice.title)
        assertEquals("Получатель · TR1234…6789", notice.text)
        assertEquals("transfer-ok:tx", notice.key)
    }

    @Test
    fun readsNestedWatcherEventWithItsExactLogIndex() {
        val payload = """
            {
                "transferEventKey": "log:3",
                "newTransactionMessage": {
                    "txid": "tx", "target_address": "recipient", "from": "sender", "to": "recipient",
                    "amount": "5000000", "token": "USDT", "type": "DEFAULT", "block_timestamp": 42
                }
            }
        """.trimIndent()

        val income = event("__json" to payload) as PushEvent.NewTransaction

        assertEquals("log:3", income.eventKey)
        assertEquals("recipient", income.targetAddress)
        assertEquals("5000000", income.amount)
    }

    @Test
    fun readsNestedTransferAndNumericDealIdFromPushy() {
        val payload = """
            {
                "receiverAddress": "recipient",
                "transferSuccessfullyMessage": {
                    "txid": "tx", "sender_address": "sender", "amount": 5000000, "transaction_type": "TRX"
                }
            }
        """.trimIndent()

        val transfer = event("__json" to payload) as PushEvent.TransferSuccess
        val deal = event("__json" to """{"dealId":54,"status":"BUYER_CREATED"}""")

        assertEquals("Получатель · recipient", transfer.notice().text)
        assertEquals(PushEvent.DealUpdate(54, "BUYER_CREATED", null), deal)
    }

    @Test
    fun acceptsBothWebhookAndProcessorReportFormats() {
        val message = """{"txid":"checked"}"""

        val webhook = event("amlPaymentSuccessfullyMessage" to message)
        val processor = event("__json" to """{"amlPaymentSuccessfullyMessage":$message}""")

        assertEquals(PushEvent.AmlPaymentSuccess("checked"), webhook)
        assertEquals(webhook, processor)
    }

    @Test
    fun rejectsMalformedTransferInsteadOfShowingUnverifiedText() {
        assertThrows(SerializationException::class.java) {
            event("__json" to """{"newTransactionMessage":{},"title":"TRX","message":"unverified"}""")
        }
    }

    @Test
    fun showsDisputeUpdateWithoutRequiringLegacyText() {
        val change = event("dealId" to "54", "action" to "BUYER_OPEN_DISPUTE") as PushEvent.DealUpdate

        assertEquals("Спор по сделке №54", change.notice().title)
        assertEquals("Покупатель открыл спор.", change.notice().text)
    }

    @Test
    fun distinguishesPaidReportDelayFromUnconfirmedPayment() {
        val delayed = event(
            "operationId" to "71",
            "operationType" to "AML_CHECK",
            "amlStatus" to "REPORT_DELAYED",
        ) as PushEvent.OperationError
        val unconfirmed = delayed.copy(amlStatus = "PAYMENT_UNCONFIRMED")

        assertEquals("Отчёт AML задерживается", delayed.notice().title)
        assertEquals("Оплата принята. Дождитесь обновления статуса в деталях перевода.", delayed.notice().text)
        assertEquals("Оплата AML не подтверждена", unconfirmed.notice().title)
    }

    @Test
    fun neverDisplaysRawProcessorErrors() {
        val failure = event(
            "operationId" to "22",
            "operationType" to "AML_CHECK",
            "reason" to "internal RPC error",
            "txId" to "a".repeat(64),
        ) as PushEvent.OperationError

        assertEquals("Проверка AML не завершена", failure.notice().title)
        assertFalse(failure.notice().text.contains("RPC"))
        assertEquals("a".repeat(64), failure.txId)
    }
}
