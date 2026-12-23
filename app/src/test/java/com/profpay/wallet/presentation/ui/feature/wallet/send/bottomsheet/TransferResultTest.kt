package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import com.profpay.core.ui.components.sot.PrismIcon
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.feature.transfer.R
import com.profpay.feature.transfer.presentation.model.TransferUiEvent
import com.profpay.feature.transfer.presentation.send.review.resultForSheet
import com.profpay.feature.transfer.presentation.model.TransferErrorMapper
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

            assertEquals(R.string.transfer_partial, result.title)
            assertEquals(R.string.transfer_understood, result.action)
            assertEquals(event.message, result.message)
            assertEquals(if (mainConfirmed) TransferOutcome.ONLY_MAIN else TransferOutcome.ONLY_COMMISSION, event.outcome)
            assertNull(event.acknowledgementId)
        }
    }
}
