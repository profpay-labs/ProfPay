package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferErrorMapper
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TransferResultTest {
    @Test
    fun onlyDismissedConfirmationsHaveAnAcknowledgementId() {
        assertNull(TransferUiEvent.Loading.resultForSheet())
        assertNull(TransferErrorMapper.toPendingEvent(TransferUiResult.Pending("pending")).acknowledgementId)
        assertEquals("new", TransferUiEvent.Success("new").acknowledgementId)
        assertEquals("old", TransferErrorMapper.previous(TransferOutcome.CONFIRMED, "old").acknowledgementId)
    }

    @Test
    fun previousAttemptKeepsTheActualResultAndItsExplanation() {
        val expected = mapOf(
            TransferOutcome.CONFIRMED to PrismIcon.Check,
            TransferOutcome.FAILED to PrismIcon.Cross,
            TransferOutcome.ONLY_MAIN to PrismIcon.Clock,
            TransferOutcome.ONLY_COMMISSION to PrismIcon.Clock,
        )
        for ((outcome, icon) in expected) {
            val event = TransferErrorMapper.previous(outcome, "old")
            val result = requireNotNull(event.resultForSheet())

            assertEquals(icon, result.icon)
            assertEquals(event.message, result.message)
            assertEquals("old", event.acknowledgementId)
        }
    }

    @Test
    fun partialTransfersAreNeitherFullSuccessNorAnInvitationToResend() {
        for (mainConfirmed in listOf(true, false)) {
            val event = TransferErrorMapper.toPendingEvent(TransferUiResult.Partial("partial", mainConfirmed))
            val result = requireNotNull(event.resultForSheet())

            assertEquals("Частичное выполнение", result.title)
            assertEquals("Понятно", result.action)
            assertEquals(event.message, result.message)
            assertEquals(if (mainConfirmed) TransferOutcome.ONLY_MAIN else TransferOutcome.ONLY_COMMISSION, event.outcome)
            assertNull(event.acknowledgementId)
        }
    }
}
