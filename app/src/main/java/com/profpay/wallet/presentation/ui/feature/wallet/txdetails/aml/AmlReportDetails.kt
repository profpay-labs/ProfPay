package com.profpay.wallet.presentation.ui.feature.wallet.txdetails.aml

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlSignal
import com.profpay.domain.aml.model.RiskLevel
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.screens.wallet.AMLType
import com.profpay.wallet.presentation.ui.screens.wallet.aml.toAmlType
import com.profpay.wallet.presentation.ui.shared.utils.convertTimestampToDateTime
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.util.Locale

@Composable
private fun RiskLevel.tint(): Color {
    val colors = MaterialTheme.colorScheme
    return when (this) {
        RiskLevel.LOW -> colors.greenColor
        RiskLevel.MEDIUM -> if (colors.isGraphite) Color(0xFFFFCA6E) else Color(0xFF986007)
        RiskLevel.HIGH -> colors.error
    }
}

@Composable
internal fun AmlTimestamp(report: AmlReport) {
    if (report.createdAtSeconds <= 0) return

    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(painterResource(R.drawable.pp_clock), "Проверено", Modifier.size(13.dp), tint)
        Text(
            text = convertTimestampToDateTime(report.createdAtSeconds * 1000),
            color = tint,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
internal fun RiskSummary(report: AmlReport, detailed: Boolean) {
    val type = report.toAmlType()
    val color = type.level.tint()
    val fontScale = LocalDensity.current.fontScale
    val diameter = (if (detailed) 86.dp else 70.dp) * fontScale.coerceAtLeast(1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { report.riskScore.toFloat() / 100f },
                modifier = Modifier.size(diameter).clearAndSetSemantics { },
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceContainer,
                strokeWidth = if (detailed) 7.dp else 5.dp,
                strokeCap = StrokeCap.Round,
            )

            Text(
                text = String.format(Locale.forLanguageTag("ru"), "%.2f%%", report.riskScore),
                color = color,
                style = MaterialTheme.typography.bodySmall,
                fontSize = if (detailed) 15.sp else 12.sp,
                letterSpacing = (-0.4).sp,
            )
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(type.label, color = color, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = type.description,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
            )
            if (detailed) AmlTimestamp(report)
        }
    }
}

@Composable
internal fun AmlReportDetails(report: AmlReport) {
    RiskSummary(report, detailed = true)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    if (report.signals.isEmpty()) {
        Text("Расшифровка отсутствует", style = MaterialTheme.typography.bodyMedium)
        return
    }

    Text("Источники средств", style = MaterialTheme.typography.bodyLarge)

    // Доли источников показываем отдельно от общей оценки риска.
    val signals = report.signals.sortedBy { it.riskLevel }
    val total = signals.sumOf { it.percentage }
    if (total > 0 && total.isFinite()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for ((level, group) in signals.groupBy { it.riskLevel }) {
                val share = group.sumOf { it.percentage }.toFloat()
                if (share > 0f) Spacer(Modifier.weight(share).height(7.dp).background(level.tint()))
            }
            if (total < 100) Spacer(Modifier.weight((100 - total).toFloat()))
        }
    }

    for (signal in signals) {
        SignalRow(signal)
    }
}

@Composable
private fun SignalRow(signal: AmlSignal) {
    val level = signal.riskLevel
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.size(8.dp).background(level.tint(), CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(signal.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = AMLType.entries.first { it.level == level }.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = String.format(Locale.forLanguageTag("ru"), "%.1f %%", signal.percentage),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
