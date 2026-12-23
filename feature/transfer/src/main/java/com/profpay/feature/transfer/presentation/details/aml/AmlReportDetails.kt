package com.profpay.feature.transfer.presentation.details.aml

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlSignal
import com.profpay.domain.aml.model.RiskLevel
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.profpay.core.ui.R as UiR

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
    val date = Date(report.createdAtSeconds * 1000)
    val formatted = SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.getDefault()).format(date)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(painterResource(UiR.drawable.pp_ui_clock), stringResource(R.string.details_aml_checked), Modifier.size(13.dp), tint)
        Text(
            text = formatted,
            color = tint,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
internal fun RiskSummary(report: AmlReport, detailed: Boolean) {
    val level = report.displayRiskLevel()
    val color = level.tint()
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
            Text(stringResource(level.label), color = color, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stringResource(level.description),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        Text(stringResource(R.string.details_aml_no_signals), style = MaterialTheme.typography.bodyMedium)
        return
    }

    Text(stringResource(R.string.details_aml_sources), style = MaterialTheme.typography.titleSmall)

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
                text = stringResource(level.label),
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

private val RiskLevel.label: Int
    get() = when (this) {
        RiskLevel.LOW -> R.string.details_aml_risk_low
        RiskLevel.MEDIUM -> R.string.details_aml_risk_medium
        RiskLevel.HIGH -> R.string.details_aml_risk_high
    }

private val RiskLevel.description: Int
    get() = when (this) {
        RiskLevel.LOW -> R.string.details_aml_risk_low_help
        RiskLevel.MEDIUM -> R.string.details_aml_risk_medium_help
        RiskLevel.HIGH -> R.string.details_aml_risk_high_help
    }
