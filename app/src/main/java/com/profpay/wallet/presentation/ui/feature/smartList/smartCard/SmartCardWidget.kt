package com.profpay.wallet.presentation.ui.feature.smartList.smartCard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.viewmodel.smartcontract.DealCardState
import com.profpay.wallet.presentation.viewmodel.smartcontract.SmartContractButtonType

@Composable
internal fun SmartCardWidget(
    index: Int,
    card: DealCardState,
    onDetails: () -> Unit,
    onCopy: (String) -> Unit,
    onExplorer: (String) -> Unit,
    onAction: (SmartContractButtonType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val deal = card.deal
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 5.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Сделка №$index", Modifier.weight(1f), style = typography.titleSmall)

                TextButton(onClick = onDetails) {
                    Text("Детали", style = typography.labelLarge)
                    Icon(painterResource(R.drawable.pp_right), null, Modifier.size(16.dp))
                }
            }

            Text("${deal.amount.toBigInteger().toTokenAmount().tokenAmount()} USDT", style = typography.headlineSmall)
            Text(
                text = card.status,
                modifier = Modifier.padding(top = 5.dp, bottom = 6.dp),
                style = typography.bodySmall,
                color = colors.primary,
            )

            val other = card.counterparty
            val name = other.username.removePrefix("@").takeIf { it.isNotBlank() }
            Text(
                text = listOfNotNull(name?.let { "@$it" }, "ID ${other.telegramId}").joinToString("  ·  "),
                style = typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )

            HorizontalDivider(Modifier.padding(top = 10.dp), color = colors.outlineVariant)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    DealAddress("Контракт", deal.contractAddress, onCopy)
                }

                if (deal.contractAddress.isNotBlank()) {
                    IconButton(onClick = { onExplorer(deal.contractAddress) }) {
                        Icon(
                            painterResource(R.drawable.pp_external),
                            "Контракт в Tronscan",
                            Modifier.size(18.dp),
                            tint = colors.primary,
                        )
                    }
                }
            }

            DealAddress("Получатель", deal.seller.walletAddress, onCopy)
            DealAddress("Отправитель", deal.buyer.walletAddress, onCopy)

            card.feeShare?.let { fee ->
                if (card.showFeeNotice) {
                    Text(
                        text = "С вас спишется половина комиссии — ${fee.tokenAmount()} USDT. Вторую половину оплатит контрагент.",
                        style = typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            .background(colors.primaryContainer, MaterialTheme.shapes.small).padding(12.dp),
                    )
                } else {
                    DealField("Половина комиссии", "${fee.tokenAmount()} USDT")
                }
            }

            DealActions(card, onAction)
        }
    }
}
