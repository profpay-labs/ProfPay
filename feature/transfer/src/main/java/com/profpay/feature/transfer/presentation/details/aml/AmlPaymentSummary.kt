package com.profpay.feature.transfer.presentation.details.aml

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.ui.components.sot.PrismIcon
import com.profpay.core.ui.components.sot.TransferPrism
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun AmlPaymentSummary(
    quote: AmlPaymentQuote,
    walletName: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PaymentTotal(quote.totalSun)

        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            PaymentCharge(UiR.drawable.pp_ui_receipt, stringResource(R.string.details_aml_service_fee), quote.serviceFeeSun)
            HorizontalDivider(color = colors.outlineVariant)
            PaymentCharge(UiR.drawable.pp_ui_bandwidth, stringResource(R.string.details_aml_bandwidth), quote.bandwidthFeeSun)
        }

        PaymentSource(walletName)
    }
}

@Composable
private fun PaymentTotal(totalSun: Long) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val caption = if (dark) Color(0xFFBEF1E0) else Color(0xFFE0F4FF)
    val amount = buildAnnotatedString {
        append(totalSun.toBigInteger().toTokenAmount().tokenAmount())
        withStyle(SpanStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = caption)) {
            append(" TRX")
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .prismBackdrop(dark)
            .heightIn(min = 112.dp)
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.details_aml_total), style = MaterialTheme.typography.bodyMedium, color = caption)
            Text(
                text = amount,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
        }

        TransferPrism(PrismIcon.Shield, Modifier.size(82.dp))
    }
}

@Composable
private fun PaymentCharge(@DrawableRes icon: Int, label: String, amountSun: Long) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = colors.primary)
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Text(amountSun.amlPrice(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
    }
}

@Composable
private fun PaymentSource(walletName: String?) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    val wallet = walletName?.takeIf { it.isNotBlank() }

    Row(
        modifier = Modifier.fillMaxWidth()
            .background(colors.surfaceContainerHigh, shape)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(36.dp).background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(UiR.drawable.pp_ui_wallet), null, Modifier.size(19.dp), tint = colors.onPrimaryContainer)
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (wallet != null) {
                Text(wallet, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = stringResource(R.string.details_aml_payment_source),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

internal fun Long.amlPrice(): String = "${toBigInteger().toTokenAmount().tokenAmount()} TRX"
