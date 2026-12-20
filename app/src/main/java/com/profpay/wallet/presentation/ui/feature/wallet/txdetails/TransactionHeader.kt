package com.profpay.wallet.presentation.ui.feature.wallet.txdetails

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.format.formatCurrency
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.dto.TokenName

@Composable
internal fun TransactionTitle(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (colors.isGraphite) colors.onBackground else Color.White

    Box(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 52.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).padding(start = 7.dp)) {
            Icon(painterResource(R.drawable.pp_back), "Назад", tint = foreground)
        }

        Text(
            text = "Детали операции",
            modifier = Modifier.padding(start = 55.dp, end = if (LocalConnection.current.issue == null) 55.dp else 66.dp),
            color = foreground,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        ConnectionCapsule(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), compact = true)
    }
}

@Composable
internal fun TransactionHeader(tx: Transaction, trxRate: Double) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (colors.isGraphite) colors.onBackground else Color.White
    val asset = TokenName.entries.firstOrNull { it.tokenName == tx.tokenName }
    val amount = tx.amount.toTokenAmount()

    val fiat = when (asset) {
        TokenName.USDT -> amount
        TokenName.TRX -> if (trxRate.isFinite() && trxRate > 0) amount * trxRate.toBigDecimal() else null
        null -> null
    }

    val completed = tx.status == TransferOutcome.ONLY_MAIN.name ||
        (tx.statusCode == TransactionStatusCode.SUCCESS && tx.status != TransferOutcome.ONLY_COMMISSION.name)
    val direction = when (tx.type) {
        TransactionType.RECEIVE -> if (completed) "Получено" else "Входящий перевод"
        TransactionType.SEND -> if (completed) "Отправлено" else "Исходящий перевод"
        TransactionType.BETWEEN_YOURSELF -> "Между сотами"
        TransactionType.TRIGGER_SMART_CONTRACT -> "Вызов контракта"
        TransactionType.CENTRAL_ADDRESS -> "Центральный адрес"
        TransactionType.UNKNOWN -> "Операция"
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
            if (asset != null) Image(painterResource(asset.paintIconId), null, Modifier.size(22.dp))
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
