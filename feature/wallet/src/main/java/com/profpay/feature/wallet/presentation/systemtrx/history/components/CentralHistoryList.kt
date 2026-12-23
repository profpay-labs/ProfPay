package com.profpay.feature.wallet.presentation.systemtrx.history.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.sot.sotBackground
import com.profpay.core.ui.components.sot.sotDigit
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralDay
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralHistory
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.listTitle
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import com.profpay.core.ui.R as UiR

private val monthFormat = DateTimeFormatter.ofPattern("MMMM", Locale.forLanguageTag("ru"))
private val cardRadius = 20.dp
private const val MotionMillis = 260

@Composable
internal fun CentralHistoryList(
    history: CentralHistory,
    hidden: Boolean,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    initialTransactionId: Long? = null,
) {
    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable(initialTransactionId) { mutableStateOf(initialTransactionId) }
    var expanded by rememberSaveable {
        mutableStateOf(history.days.take(2).map { it.date.toEpochDay() })
    }

    LazyColumn(
        modifier = modifier,
        state = list,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 19.dp, bottom = 16.dp + bottomPadding),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.central_history_operations),
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
        }

        history.days.forEach { day ->
            val id = day.date.toEpochDay()
            val open = id in expanded
            val key = "day:$id"

            item(key = key, contentType = "day") {
                CentralDayHeader(
                    day = day,
                    hidden = hidden,
                    expanded = open,
                    modifier = Modifier.animateItem(placementSpec = tween(MotionMillis)).padding(top = 10.dp),
                    onToggle = {
                        expanded = if (open) expanded - id else expanded + id

                        // Если заголовок у нижнего края, поднимаем его вместе с открывающимися строками.
                        val layout = list.layoutInfo
                        val item = layout.visibleItemsInfo.firstOrNull { it.key == key }
                        val visibleEnd = layout.viewportEndOffset - layout.afterContentPadding
                        if (!open && item != null && item.offset + item.size * 2 > visibleEnd) {
                            scope.launch { list.animateScrollToItem(item.index) }
                        }
                    },
                )
            }

            if (open) {
                itemsIndexed(
                    items = day.transactions,
                    key = { _, tx -> tx.transactionId },
                    contentType = { _, _ -> "transfer" },
                ) { index, tx ->
                    val bottom = if (index == day.transactions.lastIndex) cardRadius else 0.dp
                    Column(
                        Modifier
                            .animateItem(
                                fadeInSpec = tween(190),
                                placementSpec = tween(MotionMillis),
                                fadeOutSpec = tween(130),
                            )
                            .clip(RoundedCornerShape(bottomStart = bottom, bottomEnd = bottom))
                            .background(colors.surface),
                    ) {
                        HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.outlineVariant)
                        CentralTransferRow(
                            transaction = tx,
                            address = history.address,
                            hidden = hidden,
                            onClick = { selected = tx.transactionId },
                        )
                    }
                }
            }
        }
    }

    selected?.let { id ->
        val transaction = history.days.firstNotNullOfOrNull { day -> day.transactions.find { it.transactionId == id } }
        if (transaction != null) {
            CentralTransferDetails(
                transaction = transaction,
                address = history.address,
                hidden = hidden,
                onDismiss = { selected = null },
            )
        }
    }
}

@Composable
private fun CentralDayHeader(
    day: CentralDay,
    hidden: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography

    val rotation = animateFloatAsState(if (expanded) 180f else 0f, tween(MotionMillis), label = "dayChevron")
    val bottom = if (expanded) 0.dp else cardRadius

    val month = day.date.format(monthFormat)
    val label = if (day.date.year == LocalDate.now().year) month else "$month ${day.date.year}"
    val total = remember(day.changeSun, hidden) { day.changeSun.historyAmount(hidden) }
    val state = stringResource(if (expanded) R.string.central_history_expanded else R.string.central_history_collapsed)
    val action = stringResource(if (expanded) R.string.central_history_collapse else R.string.central_history_expand)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius, cardRadius, bottom, bottom))
            .background(colors.surface)
            .semantics { stateDescription = state }
            .clickable(role = Role.Button, onClickLabel = action, onClick = onToggle)
            .heightIn(min = 68.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier
                .size(43.dp, 38.dp)
                .sotBackground(colors.primaryContainer)
                .sotDigit(day.date.dayOfMonth, 0.44f) { colors.primary },
        )

        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.padding(end = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = label,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "${day.date.dayOfMonth} $label" },
                    style = styles.compactAction,
                    color = colors.onSurface,
                )
                Text(transferCount(day.transactions.size), style = styles.labelSmall, color = colors.onSurfaceVariant)
            }

            Text(
                text = total,
                style = styles.listTitle,
                color = if (!hidden && day.changeSun?.signum() == 1) colors.greenColor else colors.onSurface,
            )
        }

        Icon(
            painterResource(UiR.drawable.pp_ui_down),
            contentDescription = null,
            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation.value },
            tint = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun transferCount(count: Int): String {
    val label = when {
        count % 100 in 11..14 -> R.string.central_history_transfers_many
        count % 10 == 1 -> R.string.central_history_transfers_one
        count % 10 in 2..4 -> R.string.central_history_transfers_few
        else -> R.string.central_history_transfers_many
    }

    return stringResource(label, count.toString())
}
