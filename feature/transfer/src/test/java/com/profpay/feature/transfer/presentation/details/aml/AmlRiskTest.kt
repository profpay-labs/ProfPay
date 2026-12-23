package com.profpay.feature.transfer.presentation.details.aml

import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.model.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class AmlRiskTest {
    private val report = AmlReport(
        id = 1,
        amlId = "sample",
        riskScore = 0.0,
        status = AmlStatus.SUCCESS,
        signals = emptyList(),
        createdAtSeconds = 0,
    )

    @Test
    fun riskThresholdsMatchExistingWallet() {
        assertEquals(RiskLevel.LOW, report.copy(riskScore = 49.99).displayRiskLevel())
        assertEquals(RiskLevel.MEDIUM, report.copy(riskScore = 50.0).displayRiskLevel())
        assertEquals(RiskLevel.MEDIUM, report.copy(riskScore = 69.99).displayRiskLevel())
        assertEquals(RiskLevel.HIGH, report.copy(riskScore = 70.0).displayRiskLevel())
    }
}
