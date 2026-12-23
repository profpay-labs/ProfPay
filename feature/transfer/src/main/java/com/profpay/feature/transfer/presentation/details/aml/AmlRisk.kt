package com.profpay.feature.transfer.presentation.details.aml

import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.RiskLevel

internal fun AmlReport.displayRiskLevel(): RiskLevel = when {
    riskScore >= HIGH_RISK_THRESHOLD -> RiskLevel.HIGH
    riskScore >= MEDIUM_RISK_THRESHOLD -> RiskLevel.MEDIUM
    else -> RiskLevel.LOW
}

private const val HIGH_RISK_THRESHOLD = 70.0
private const val MEDIUM_RISK_THRESHOLD = 50.0
