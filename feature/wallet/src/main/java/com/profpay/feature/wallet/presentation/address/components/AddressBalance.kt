package com.profpay.feature.wallet.presentation.address.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.ui.components.sot.sotDigit
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.sot.prismContours
import com.profpay.feature.wallet.presentation.components.sot.prismGlass
import com.profpay.feature.wallet.presentation.components.sot.sotTitle
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.math.BigInteger
import com.profpay.core.ui.R as UiR

@Composable
internal fun AddressBalance(
    cell: WalletAddressLocal,
    token: TokenType,
    available: BigInteger?,
    onSend: () -> Unit,
    onReceive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val styles = MaterialTheme.typography
    val amount = remember(available) { available?.toTokenAmount()?.feeAmount() } ?: "—"
    val send = onSend.takeIf { available != null && available.signum() > 0 }
    var details by remember(cell.id) { mutableStateOf(false) }

    Column(modifier.padding(horizontal = 20.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = this.maxWidth.value / LocalDensity.current.fontScale < 320f

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.wallet_address_available),
                        color = Color.White.copy(alpha = 0.85f),
                        style = styles.bodyMedium,
                    )

                    Row(
                        modifier = Modifier.padding(top = 5.dp).heightIn(min = 43.dp).wrapContentHeight(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = amount,
                            modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                            style = styles.displayMedium.copy(color = Color.White),
                            autoSize = PreferSingleLine(maxFontSize = 39.sp),
                        )
                        Text(
                            text = token.tokenName,
                            modifier = Modifier.alignByBaseline(),
                            style = styles.titleMedium,
                            fontSize = if (compact || amount.length > 9) 15.sp else 20.sp,
                            color = Color.White,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.wallet_address_info),
                            ) { details = true }
                            .heightIn(min = 44.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatAddress(cell.address, if (compact) 5 else 7),
                            modifier = Modifier.weight(1f, fill = false),
                            color = Color.White.copy(alpha = 0.9f),
                            style = styles.detail,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                        )
                        Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(15.dp), tint = Color.White)
                    }
                }

                val index = cell.sotIndex.toInt()
                if (index in 0..6) {
                    AddressPrism(index + 1, Modifier.size(if (compact) 96.dp else 136.dp, 104.dp))
                }
            }
        }

        AddressActions(send, onReceive)
    }

    if (details) {
        AddressDetailsSheet(
            title = cell.sotTitle(),
            address = cell.address,
            balance = "$amount ${token.tokenName}",
            onSend = send,
            onReceive = onReceive,
            onDismiss = { details = false },
        )
    }
}

@Composable
private fun AddressPrism(number: Int, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val ink = if (dark) Color(0xFF136457) else Color(0xFF1545B0)

    BoxWithConstraints(modifier.prismContours(dark), contentAlignment = Alignment.TopCenter) {
        val width = minOf(this.maxWidth, 112.dp)
        val face = Modifier.size(width, width * 0.62f)
        val top = (this.maxHeight - width * 0.89f) / 2 - 4.dp

        // Два полупрозрачных слоя под лицевой гранью повторяют глубину призмы на карте.
        for (layer in 2 downTo 1) {
            Box(
                Modifier.offset(y = top + width * 0.09f * layer)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = if (layer == 2) 0.27f else 0.55f
                    }
                    .then(face)
                    .prismGlass(dark) { 1f },
            )
        }
        Box(Modifier.offset(y = top).then(face).prismGlass(dark) { 1f }.sotDigit(number, 0.43f) { ink })
    }
}
