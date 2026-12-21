package com.profpay.wallet.presentation.ui.feature.wallet.walletArchivalSots

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import java.math.BigInteger

@Composable
internal fun CardArchivalAddressFeature(
    tokenName: String,
    goToWalletAddress: () -> Unit,
    addressWithTokens: AddressWithTokensLocal,
) {
    val tokenEntity = addressWithTokens.tokens.firstOrNull { it.tokenName == tokenName }

    val balanceWF = tokenEntity?.availableBalance ?: BigInteger.ZERO

    Card(
        shape = RoundedCornerShape(16.dp),
        modifier =
            Modifier
                .padding(vertical = 4.dp)
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        onClick = goToWalletAddress,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, 8.dp)) {
                    Text(
                        text =
                            "${addressWithTokens.address.address.take(7)}..." +
                                "${addressWithTokens.address.address.takeLast(7)} ",
                        style = MaterialTheme.typography.bodyLarge,
                    )

                    if (balanceWF > BigInteger.ZERO) {
                        Text(
                            text = "$${balanceWF.toTokenAmount()}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}
