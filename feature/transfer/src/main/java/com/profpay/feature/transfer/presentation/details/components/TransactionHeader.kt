package com.profpay.feature.transfer.presentation.details.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.format.formatCurrency
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun TransactionTitle(
    onBack: () -> Unit,
    hasConnectionIssue: Boolean,
    connectionIndicator: @Composable (Modifier) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (colors.isGraphite) colors.onBackground else Color.White

    Box(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 52.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).padding(start = 7.dp)) {
            Icon(painterResource(UiR.drawable.pp_ui_back), stringResource(R.string.details_back), tint = foreground)
        }

        Text(
            text = stringResource(R.string.details_title),
            modifier = Modifier.padding(start = 55.dp, end = if (hasConnectionIssue) 66.dp else 55.dp),
            color = foreground,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        connectionIndicator(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
    }
}

@Composable
internal fun TransactionHeader(tx: Transaction, trxRate: Double) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (colors.isGraphite) colors.onBackground else Color.White
    val asset = TokenType.entries.firstOrNull { it.tokenName == tx.tokenName }
    val icon = when (asset) {
        TokenType.USDT -> UiR.drawable.pp_ui_usdt_tron
        TokenType.TRX -> UiR.drawable.pp_ui_trx_tron
        null -> null
    }
    val amount = tx.amount.toTokenAmount()

    val fiat = when (asset) {
        TokenType.USDT -> amount
        TokenType.TRX -> if (trxRate.isFinite() && trxRate > 0) amount * trxRate.toBigDecimal() else null
        null -> null
    }

    val completed = tx.status == TransferOutcome.ONLY_MAIN.name ||
        (tx.statusCode == TransactionStatusCode.SUCCESS && tx.status != TransferOutcome.ONLY_COMMISSION.name)
    val direction = when (tx.type) {
        TransactionType.RECEIVE -> if (completed) stringResource(R.string.details_received) else stringResource(R.string.details_incoming)
        TransactionType.SEND -> if (completed) stringResource(R.string.details_sent) else stringResource(R.string.details_outgoing)
        TransactionType.BETWEEN_YOURSELF -> stringResource(R.string.details_between_cells)
        TransactionType.TRIGGER_SMART_CONTRACT -> stringResource(R.string.details_contract_call)
        TransactionType.CENTRAL_ADDRESS -> stringResource(R.string.details_central_address)
        TransactionType.UNKNOWN -> stringResource(R.string.details_operation)
    }
    val sign = when {
        !completed -> ""
        tx.type == TransactionType.RECEIVE -> "+"
        tx.type == TransactionType.SEND -> "−"
        else -> ""
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 15.dp, bottom = 25.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Image(painterResource(icon), null, Modifier.size(22.dp))
            Text(direction, color = foreground, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }

        val quantity = "$sign${amount.tokenAmount()} ${tx.tokenName}"
        BasicText(
            text = quantity,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.displayMedium.copy(color = foreground, textAlign = TextAlign.Center),
            autoSize = PreferSingleLine(maxFontSize = 32.sp, minFontSize = 16.sp),
        )

        Text(
            text = fiat?.let { "≈ ${it.formatCurrency()} $" } ?: "—",
            modifier = Modifier.padding(top = 5.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = foreground.copy(alpha = 0.88f),
        )
    }
}
