package com.profpay.wallet.presentation.ui.feature.wallet.txdetails.aml

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.ErrorSignal
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.extensions.protectFromTapjacking
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.TransactionSheet
import com.profpay.wallet.presentation.ui.theme.inlineAction
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlFeeState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlUiState

private enum class AmlSheet { Report, Payment }

@Composable
internal fun AmlSection(
    state: AmlUiState,
    walletName: String?,
    fee: AmlFeeState,
    paying: Boolean,
    downloading: Boolean,
    canLoadReport: Boolean = true,
    canPay: Boolean = true,
    onRefresh: () -> Unit,
    onRenewReport: () -> Unit = {},
    onRetryFee: () -> Unit,
    onPay: (AmlPaymentQuote) -> Unit,
    onPdf: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val report = (state as? AmlUiState.Success)?.report
    var sheet by remember { mutableStateOf<AmlSheet?>(null) }

    LaunchedEffect(canPay, state) {
        if (sheet == AmlSheet.Payment && (!canPay || state is AmlUiState.Pending || report != null)) {
            sheet = null
        }
    }

    var dismissed by remember(state) { mutableStateOf(false) }
    if (state is AmlUiState.Error && !dismissed) {
        AnimatedVisibility(
            visibleState = remember { MutableTransitionState(false).apply { targetState = true } },
            enter = fadeIn(tween(190)) + slideInVertically(tween(230)) { it / 4 },
        ) {
            ErrorSignal(
                title = "Отчёт AML недоступен",
                message = state.message,
                icon = R.drawable.pp_error_report,
                onDismiss = { dismissed = true },
                action = SignalAction("Повторить запрос", onRefresh, retry = true),
            )
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(20.dp))
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (report != null) 4.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterVertically).padding(end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.pp_shield), null, Modifier.size(20.dp), colors.primary)
                Text("Проверка AML", style = MaterialTheme.typography.titleSmall)
            }
            if (report != null) {
                Row(Modifier.align(Alignment.CenterVertically)) { AmlTimestamp(report) }
            }
        }

        when (state) {
            AmlUiState.Loading -> AmlProgress("Загружаем отчёт")

            is AmlUiState.Pending -> {
                if (state.delayed) {
                    Text("Проверка заняла больше времени", style = MaterialTheme.typography.titleSmall)
                } else {
                    AmlProgress("Ожидаем результат проверки")
                }

                val message = if (canLoadReport) {
                    "Статус обновится автоматически. Повторная оплата не нужна."
                } else {
                    "Обновим статус, когда появится связь."
                }
                Text(message, style = MaterialTheme.typography.bodyMedium)
                if (canLoadReport) RefreshButton("Проверить статус", onRefresh)
            }

            AmlUiState.ReviewRequired -> {
                Text("Проверка требует внимания", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Отчёт пока недоступен. Повторно платить не нужно. Если статус не изменится, обратитесь в поддержку.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (canLoadReport) RefreshButton("Проверить статус", onRefresh)
            }

            AmlUiState.Missing, AmlUiState.Failed -> {
                val text = if (state == AmlUiState.Missing) {
                    "Отчёта пока нет. Проверьте происхождение средств по этому переводу."
                } else {
                    "Оплата не прошла. Можно создать новый запрос."
                }
                Text(text, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

                when {
                    paying -> AmlProgress("Обрабатываем оплату")
                    !canPay -> Text("Оплата временно недоступна", style = MaterialTheme.typography.bodyMedium)
                    fee is AmlFeeState.Ready -> Button(
                        onClick = { sheet = AmlSheet.Payment },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Получить отчёт · ${fee.quote.totalSun.amlPrice()}")
                    }
                    fee is AmlFeeState.Unavailable -> RefreshButton("Повторить запрос цены", onRetryFee)
                    else -> AmlProgress("Уточняем стоимость")
                }
            }

            is AmlUiState.Error -> {
                RefreshButton("Повторить запрос", onRefresh)
            }

            is AmlUiState.Success -> {
                RiskSummary(state.report, detailed = false)
                if (!canLoadReport) {
                    Text(
                        "Последний загруженный отчёт. Для обновления и PDF нужна связь.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else if (state.refreshing) {
                    AmlProgress("Обновляем отчёт")
                } else if (state.refreshFailed) {
                    Text("Показан последний готовый отчёт.", style = MaterialTheme.typography.bodyMedium)
                }

                HorizontalDivider(color = colors.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { sheet = AmlSheet.Report }, contentPadding = PaddingValues(0.dp)) {
                        Text("Расшифровка", style = MaterialTheme.typography.inlineAction)
                        Icon(painterResource(R.drawable.pp_right), null, Modifier.padding(start = 5.dp).size(16.dp))
                    }
                    TextButton(onClick = onPdf, enabled = canLoadReport && !downloading, contentPadding = PaddingValues(0.dp)) {
                        PdfLabel(downloading, "PDF")
                    }
                }
            }
        }
    }

    when (sheet) {
        AmlSheet.Report -> if (state is AmlUiState.Success) {
            TransactionSheet("Отчёт AML", onDismiss = { sheet = null }) {
                AmlReportDetails(state.report)
                Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            sheet = null
                            onPdf()
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 46.dp),
                        enabled = canLoadReport && !downloading,
                        contentPadding = PaddingValues(8.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        PdfLabel(downloading, "Скачать PDF")
                    }
                    FilledTonalButton(
                        onClick = onRenewReport,
                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 46.dp),
                        enabled = canLoadReport && !state.refreshing,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(8.dp),
                    ) {
                        Icon(painterResource(R.drawable.pp_refresh), null, Modifier.size(17.dp))
                        Text(
                            if (state.refreshing) "Обновляем" else "Обновить",
                            Modifier.padding(start = 6.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        AmlSheet.Payment -> if (canPay && report == null) TransactionSheet(
            title = "Оплата AML",
            onDismiss = { sheet = null },
        ) {
            when (fee) {
                AmlFeeState.Loading -> AmlProgress("Уточняем стоимость")
                AmlFeeState.Unavailable -> RefreshButton("Повторить запрос цены", onRetryFee)
                is AmlFeeState.Ready -> {
                    AmlPaymentSummary(fee.quote, walletName)

                    Button(
                        onClick = {
                            sheet = null
                            onPay(fee.quote)
                        },
                        enabled = !paying,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).protectFromTapjacking(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text("Подтвердить оплату", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        null -> Unit
    }
}

@Composable
private fun PdfLabel(downloading: Boolean, label: String) {
    if (downloading) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
    } else {
        Icon(painterResource(R.drawable.pp_download), null, Modifier.size(17.dp))
    }
    Text(label, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.inlineAction, textAlign = TextAlign.Center)
}

@Composable
private fun RefreshButton(label: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
    ) {
        Icon(painterResource(R.drawable.pp_refresh), null, Modifier.size(17.dp))
        Text(label, Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun AmlProgress(label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
