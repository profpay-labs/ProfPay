package com.profpay.feature.wallet.presentation.archive.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import java.math.BigInteger

@Composable
fun ArchivedCellsList(
    addresses: List<AddressWithTokensLocal>,
    tokenName: String,
    bottomPadding: Dp,
    onOpenAddress: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 12.dp + bottomPadding),
    ) {
        items(addresses, key = { it.address.id }) { entry ->
            ArchivedCellCard(
                entry = entry,
                tokenName = tokenName,
                onClick = { onOpenAddress(entry.address.address) },
            )
        }
    }
}

@Composable
private fun ArchivedCellCard(entry: AddressWithTokensLocal, tokenName: String, onClick: () -> Unit) {
    val address = entry.address.address
    val token = entry.tokens.firstOrNull { it.tokenName == tokenName }
    val balance = token?.availableBalance ?: BigInteger.ZERO

    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.padding(vertical = 4.dp).fillMaxWidth().height(IntrinsicSize.Min),
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = "${address.take(7)}...${address.takeLast(7)} ",
                        style = MaterialTheme.typography.bodyLarge,
                    )

                    if (balance > BigInteger.ZERO) {
                        Text(
                            text = "$${balance.toTokenAmount()}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyArchive(message: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
    }
}
