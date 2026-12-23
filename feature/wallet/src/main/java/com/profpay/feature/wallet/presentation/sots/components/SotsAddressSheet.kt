package com.profpay.feature.wallet.presentation.sots.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.sots.SotBalance
import com.profpay.core.ui.R as UiR

@Composable
internal fun SotsAddressSheet(
    cells: List<SotBalance>,
    selectedIndex: Int,
    token: TokenType,
    expanded: Boolean,
    peekHeight: Dp,
    bottomPadding: Dp,
    onToggle: () -> Unit,
    onAddress: (SotBalance) -> Unit,
    onReceive: (SotBalance) -> Unit,
    onReplace: (SotBalance) -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val previewCount = ((peekHeight - 60.dp) / 56.dp).toInt().coerceIn(1, 3)
    val rows = if (expanded) cells else cells.sortedByDescending { it.index == selectedIndex }.take(previewCount)
    val rowHeight = if (expanded) 64.dp else ((peekHeight - 62.dp) / previewCount).coerceIn(56.dp, 82.dp)

    LaunchedEffect(selectedIndex, expanded) {
        list.scrollToItem(0)
    }

    Column(modifier.fillMaxHeight().padding(horizontal = 15.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val title = if (expanded) R.string.wallet_sots_all_addresses else R.string.wallet_sots_my_addresses

            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (expanded) {
                IconButton(onClick = onToggle) {
                    Icon(painterResource(UiR.drawable.pp_ui_close), stringResource(R.string.wallet_sots_back_to_grid))
                }
            } else {
                TextButton(onClick = onToggle) {
                    Text(
                        text = stringResource(R.string.wallet_sots_all_count, cells.size.toString()),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Icon(painterResource(UiR.drawable.pp_ui_down), null, Modifier.size(16.dp).rotate(180f))
                }
            }
        }

        LazyColumn(
            state = list,
            contentPadding = PaddingValues(bottom = bottomPadding),
            modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(21.dp)),
        ) {
            itemsIndexed(rows, key = { _, cell -> cell.address.id }) { index, cell ->
                val last = index == rows.lastIndex
                val corners = if (last) {
                    RoundedCornerShape(bottomStart = 21.dp, bottomEnd = 21.dp)
                } else {
                    RoundedCornerShape(0.dp)
                }

                Column(
                    Modifier.animateItem(placementSpec = tween(260))
                        .background(MaterialTheme.colorScheme.surface, corners)
                        .clip(corners),
                ) {
                    SotAddressCard(
                        cell = cell,
                        selected = cell.index == selectedIndex,
                        token = token,
                        onAddressClick = { onAddress(cell) },
                        onReceive = { onReceive(cell) },
                        onReplace = { onReplace(cell) },
                        modifier = Modifier.heightIn(min = rowHeight),
                    )

                    if (!last) {
                        HorizontalDivider(Modifier.padding(start = 62.dp, end = 15.dp), thickness = 0.5.dp)
                    }
                }
            }

            if (expanded) {
                item(key = "archive") {
                    TextButton(onClick = onArchive, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.wallet_sots_archive), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
