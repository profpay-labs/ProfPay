package com.profpay.wallet.presentation.ui.screens.wallet

import com.profpay.domain.aml.model.RiskLevel

enum class AMLType(
    val level: RiskLevel,
    val label: String,
    val description: String,
) {
    HIGH_RISC(
        RiskLevel.HIGH,
        "Высокий риск",
        "Биржи могут заблокировать перевод. Проверьте источники средств.",
    ),
    MEDIUM_RISC(
        RiskLevel.MEDIUM,
        "Средний риск",
        "Биржа может запросить подтверждение происхождения средств.",
    ),
    LOW_RISC(
        RiskLevel.LOW,
        "Низкий риск",
        "Вероятность блокировки перевода на бирже низкая.",
    ),
}
