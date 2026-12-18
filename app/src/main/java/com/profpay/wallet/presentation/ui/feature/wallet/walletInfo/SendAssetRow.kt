package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.asDollars
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.math.BigDecimal

@Composable
internal fun SendAssetRow(
    token: TokenLocal,
    @DrawableRes icon: Int,
    rate: BigDecimal,
    hidden: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val shape = RoundedCornerShape(20.dp)
    val glass = if (dark) {
        listOf(Color(0x1EFFFFFF), Color(0x0BFFFFFF))
    } else {
        listOf(Color(0x32FFFFFF), Color(0x17FFFFFF))
    }
    val balance = token.availableBalance.toTokenAmount()
    val quantity = if (hidden) "••••" else balance.tokenAmount()
    val equivalent = if (hidden) "••••" else balance.asDollars(token.tokenName, rate)?.let { "≈ $it" } ?: "—"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(glass))
            .border(1.dp, if (dark) Color(0x3BCAFFEB) else Color(0x4AE3F2FF), shape)
            .clickable(role = Role.Button, onClickLabel = "Отправить ${token.tokenName}", onClick = onClick)
            .heightIn(min = 75.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(42.dp))

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(
                text = "$quantity ${token.tokenName}",
                style = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp),
                maxLines = 2,
            )
            BasicText(
                text = equivalent,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (dark) Color(0xFFCCF9EC) else Color(0xFFDAE9FF),
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 13.sp),
                maxLines = 2,
            )
        }

        Icon(
            painterResource(R.drawable.pp_send),
            contentDescription = null,
            modifier = Modifier
                .size(34.dp)
                .background(if (dark) Color(0xFFB1FFE2) else Color(0xFFE1F4FF), CircleShape)
                .padding(7.dp),
            tint = if (dark) Color(0xFF117361) else Color(0xFF2251CE),
        )
    }
}
