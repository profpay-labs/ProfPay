package com.profpay.feature.contract.presentation.overview.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.ui.R as UiR
import com.profpay.feature.contract.presentation.overview.ContractOverview
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine

@Composable
internal fun ActiveContractHeader(
    overview: ContractOverview,
    address: String,
    onCopy: (String) -> Unit,
    onExplorer: (String) -> Unit,
    onReissue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typography = MaterialTheme.typography
    val muted = Color.White.copy(alpha = 0.88f)

    Column(modifier.padding(start = 20.dp, end = 20.dp, bottom = 22.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Баланс контракта", color = muted, style = typography.bodyMedium)
            ContractAddress(address, onCopy, onExplorer)
        }

        val amount = overview.balance?.tokenAmount() ?: "—"
        BasicText(
            text = "$amount USDT",
            style = typography.displayMedium.copy(color = Color.White),
            autoSize = PreferSingleLine(maxFontSize = 32.sp, minFontSize = 16.sp),
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 19.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Count("Открытых", overview.openDeals)
            Count("Закрытых", overview.closedDeals)
        }

        ContractAction("Перевыпустить контракт", onReissue) {
            Icon(painterResource(UiR.drawable.pp_ui_refresh), null, Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Count(label: String, value: String?) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.88f))
        Text(value ?: "—", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ContractAddress(address: String, onCopy: (String) -> Unit, onExplorer: (String) -> Unit) {
    var expanded by remember(address) { mutableStateOf(false) }

    Box {
        Box(
            modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.background(Color.White.copy(alpha = 0.14f), CircleShape)
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${address.take(4)}…${address.takeLast(4)}", style = MaterialTheme.typography.labelMedium)
                Icon(painterResource(UiR.drawable.pp_ui_down), "Меню адреса контракта", Modifier.size(16.dp))
            }
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Скопировать") },
                leadingIcon = { Icon(painterResource(UiR.drawable.pp_ui_copy), null) },
                onClick = {
                    expanded = false
                    onCopy(address)
                },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Открыть в Tronscan") },
                leadingIcon = { Icon(painterResource(UiR.drawable.pp_ui_external), null) },
                onClick = {
                    expanded = false
                    onExplorer(address)
                },
            )
        }
    }
}
