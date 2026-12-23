package com.profpay.feature.wallet.presentation.systemtrx.history.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.ui.components.sot.PrismIcon
import com.profpay.core.ui.components.sot.TransferPrism
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.paragraph
import java.math.BigInteger
import com.profpay.core.ui.R as UiR

@Composable
internal fun CentralAddressBalance(
    balanceSun: BigInteger?,
    hidden: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val styles = MaterialTheme.typography
    val muted = Color.White.copy(alpha = 0.88f)
    val amount = remember(balanceSun, hidden) {
        if (hidden) "•••••" else balanceSun?.toTokenAmount()?.tokenAmount() ?: "—"
    }

    BoxWithConstraints(modifier.padding(start = 22.dp, end = 15.dp, bottom = 8.dp)) {
        val compact = this.maxWidth.value / LocalDensity.current.fontScale < 280f
        val prismSize = minOf(this.maxWidth * (if (compact) 0.22f else 0.34f), 122.dp)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(bottom = 9.dp)) {
                Row(
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onToggle)
                        .heightIn(min = 44.dp)
                        .padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(stringResource(R.string.central_history_balance), color = muted, style = styles.paragraph)
                    Icon(
                        painterResource(if (hidden) UiR.drawable.pp_ui_hide else UiR.drawable.pp_ui_eye),
                        contentDescription = stringResource(
                            if (hidden) R.string.central_history_show_amounts else R.string.central_history_hide_amounts,
                        ),
                        modifier = Modifier.size(19.dp),
                        tint = muted,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BasicText(
                        text = amount,
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                        style = styles.displayMedium.copy(color = Color.White),
                        autoSize = PreferSingleLine(maxFontSize = 38.sp),
                    )
                    Text(
                        "TRX",
                        modifier = Modifier.alignByBaseline(),
                        color = Color.White,
                        style = styles.titleMedium,
                        fontSize = if (compact || amount.length > 10) 14.sp else 20.sp,
                    )
                }
            }

            TransferPrism(PrismIcon.Tron, Modifier.size(prismSize))
        }
    }
}
