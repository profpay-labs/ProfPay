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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.ErrorSignal
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.extensions.protectFromTapjacking
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.TransactionSheet
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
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
    onRefresh: () -> Unit,
    onRetryFee: () -> Unit,
    onPay: (Long) -> Unit,
    onPdf: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val online = LocalConnection.current.issue == null
    val report = (state as? AmlUiState.Success)?.report
    var sheet by remember(state) { mutableStateOf<AmlSheet?>(null) }

    LaunchedEffect(online) {
        if (!online && sheet == AmlSheet.Payment) sheet = null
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
                Text("Проверка AML", style = MaterialTheme.typography.bodyLarge)
            }
            if (report != null) {
                Row(Modifier.align(Alignment.CenterVertically)) { AmlTimestamp(report) }
            }
        }

        when (state) {
            AmlUiState.Loading -> AmlProgress("Загружаем отчёт")

            AmlUiState.Pending -> {
                AmlProgress("Ожидаем результат проверки")
                Text("Пришлём уведомление, когда отчёт будет готов. Статус можно проверить без повторной оплаты.", style = MaterialTheme.typography.bodyMedium)
                RefreshButton("Проверить статус", onRefresh)
            }

            AmlUiState.Missing, AmlUiState.Failed -> {
                val text = if (state == AmlUiState.Missing) {
                    "Отчёта пока нет. Проверьте происхождение средств по этому переводу."
                } else {
                    "Проверка завершилась ошибкой. Можно запросить новый отчёт."
                }
                Text(text, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

                when {
                    paying -> AmlProgress("Обрабатываем оплату")
                    fee is AmlFeeState.Ready -> Button(
                        onClick = { sheet = AmlSheet.Payment },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Получить отчёт · ${fee.price()}")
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
                if (!online) {
                    Text("Последний загруженный отчёт. Для обновления и PDF нужна связь.", style = MaterialTheme.typography.bodyMedium)
                } else if (state.renewing) {
                    Text("Идёт обновление. Пока показан предыдущий отчёт.", style = MaterialTheme.typography.bodyMedium)
                    RefreshButton("Проверить статус", onRefresh)
                }
                if (paying) AmlProgress("Обрабатываем оплату")

                HorizontalDivider(color = colors.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { sheet = AmlSheet.Report }, contentPadding = PaddingValues(0.dp)) {
                        Text("Расшифровка", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Icon(painterResource(R.drawable.pp_right), null, Modifier.padding(start = 5.dp).size(16.dp))
                    }
                    TextButton(onClick = onPdf, enabled = online && !downloading, contentPadding = PaddingValues(0.dp)) {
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
                        enabled = online && !downloading,
                        contentPadding = PaddingValues(8.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        PdfLabel(downloading, "Скачать PDF")
                    }
                    if (!state.renewing) {
                        FilledTonalButton(
                            onClick = { sheet = AmlSheet.Payment },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 46.dp),
                            enabled = online && !paying,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(8.dp),
                        ) {
                            Icon(painterResource(R.drawable.pp_refresh), null, Modifier.size(17.dp))
                            Text("Обновить", Modifier.padding(start = 6.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        AmlSheet.Payment -> if (online) TransactionSheet(
            title = if (report == null) "Получить отчёт AML" else "Обновить отчёт AML",
            onDismiss = { sheet = null },
        ) {
            when (fee) {
                AmlFeeState.Loading -> AmlProgress("Уточняем стоимость")
                AmlFeeState.Unavailable -> RefreshButton("Повторить запрос цены", onRetryFee)
                is AmlFeeState.Ready -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PaymentDetail("Стоимость", fee.price())
                        if (!walletName.isNullOrBlank()) PaymentDetail("Кошелёк", walletName)
                    }

                    Text("Оплата с центрального адреса кошелька.", style = MaterialTheme.typography.bodyMedium)
                    if (report != null) {
                        Text("Обновлять отчёт можно раз в 24 часа.", style = MaterialTheme.typography.bodyMedium)
                    }

                    Button(
                        onClick = {
                            sheet = null
                            onPay(fee.sun)
                        },
                        enabled = online && !paying,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).protectFromTapjacking(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Оплатить ${fee.price()}")
                    }
                }
            }
        }
        null -> Unit
    }
}

private fun AmlFeeState.Ready.price(): String = "${sun.toBigInteger().toTokenAmount().tokenAmount()} TRX"

@Composable
private fun PaymentDetail(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
    }
}

@Composable
private fun PdfLabel(downloading: Boolean, label: String) {
    if (downloading) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
    } else {
        Icon(painterResource(R.drawable.pp_download), null, Modifier.size(17.dp))
    }
    Text(label, Modifier.padding(start = 6.dp), fontSize = 13.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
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
