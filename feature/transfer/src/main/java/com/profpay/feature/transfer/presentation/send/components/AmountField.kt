package com.profpay.feature.transfer.presentation.send.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.sectionTitle
import java.math.BigDecimal
import com.profpay.core.ui.R as UiR

@Composable
internal fun AmountField(
    sumSending: String,
    currentTokenType: TokenType,
    balance: BigDecimal,
    onSumChange: (String) -> Unit,
    trxRate: BigDecimal,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val symbol = currentTokenType.shortName
    val subtitle = if (dark) Color(0xFFCCF9EC) else Color(0xFFDAE9FF)
    val dollars = sumSending.ifEmpty { "0" }.toBigDecimalOrNull()?.asDollars(symbol, trxRate)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = minOf(this.maxWidth * 0.33f, 115.dp)
        val showPrism = this.maxWidth.value / LocalDensity.current.fontScale >= 205f && sumSending.length <= 8

        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(end = if (showPrism) width + 8.dp else 0.dp)) {
                Text(
                    text = stringResource(R.string.transfer_amount),
                    style = MaterialTheme.typography.detail,
                    color = subtitle,
                )
                SendAmountInput(sumSending, symbol, onSumChange)
                Text(
                    text = dollars?.let { "≈ $it" } ?: "—",
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitle,
                )
            }

            Text(
                text = stringResource(R.string.transfer_available, balance.tokenAmount(), symbol),
                style = MaterialTheme.typography.detail,
                color = Color.White,
                modifier = Modifier.padding(top = if (compactScreenHeight) 6.dp else 13.dp),
            )
        }

        if (showPrism) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(width)
                    .height(98.dp),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(if (dark) UiR.drawable.pp_ui_send_prism_mint else UiR.drawable.pp_ui_send_prism_blue),
                    contentDescription = null,
                    modifier = Modifier.requiredSize(width * (300f / 233f)),
                )
            }
        }
    }
}

@Composable
private fun SendAmountInput(amount: String, symbol: String, onChange: (String) -> Unit) {
    val label = stringResource(R.string.transfer_amount)
    val display = amount.replace('.', ',')
    val style = MaterialTheme.typography.displayMedium.copy(fontSize = 43.sp, color = Color.White)
    val currencyStyle = MaterialTheme.typography.sectionTitle.copy(color = Color.White)
    val measurer = rememberTextMeasurer()

    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 54.dp), contentAlignment = Alignment.CenterStart) {
        val symbolWidth = measurer.measure(symbol, currencyStyle).size.width
        val available = this.constraints.maxWidth - symbolWidth - with(LocalDensity.current) { 12.dp.toPx() }
        val textWidth = measurer.measure(display.ifEmpty { "0,00" }, style, maxLines = 1).size.width
        val fitted = style.copy(fontSize = (43f * available / textWidth.coerceAtLeast(1)).coerceIn(17f, 43f).sp)

        BasicTextField(
            value = display,
            onValueChange = { onChange(it.replace(',', '.')) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = label },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = fitted,
            singleLine = true,
            cursorBrush = SolidColor(Color.White),
            decorationBox = { field ->
                Row(
                    modifier = Modifier.heightIn(min = 50.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .width(IntrinsicSize.Min)
                            .alignByBaseline(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (display.isEmpty()) Text("0,00", style = fitted, color = Color.White.copy(alpha = 0.84f))
                        field()
                    }
                    Text(symbol, style = currencyStyle, modifier = Modifier.alignByBaseline())
                }
            },
        )
    }
}
