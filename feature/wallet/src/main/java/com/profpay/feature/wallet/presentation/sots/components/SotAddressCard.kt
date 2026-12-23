package com.profpay.feature.wallet.presentation.sots.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.ui.components.sot.sotDigit
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.sot.sotTitle
import com.profpay.feature.wallet.presentation.sots.SotBalance
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.detailStrong
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.listTitle
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import com.profpay.core.ui.R as UiR

@Composable
internal fun SotAddressCard(
    cell: SotBalance,
    selected: Boolean,
    token: TokenType,
    onAddressClick: () -> Unit,
    onReceive: () -> Unit,
    onReplace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    var menu by remember(cell.address.id) { mutableStateOf(false) }
    var confirmReplace by remember(cell.address.id) { mutableStateOf(false) }
    var amlInfo by remember(cell.address.id) { mutableStateOf(false) }

    BoxWithConstraints(modifier.fillMaxWidth().background(colors.surface), propagateMinConstraints = true) {
        val compact = this.maxWidth < 326.dp || LocalDensity.current.fontScale > 1.15f
        val amountWidth = this.maxWidth * (if (cell.amount.length > 12) 0.46f else 0.38f)
        val textGap = if (compact) 5.dp else 10.dp

        Row(
            modifier = Modifier.fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.wallet_sots_open_history),
                    onClick = onAddressClick,
                    onLongClickLabel = stringResource(R.string.wallet_sots_address_actions),
                    onLongClick = { menu = true },
                )
                .heightIn(min = 56.dp)
                .padding(start = if (compact) 8.dp else 14.dp, end = if (compact) 14.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SotBadge(cell.index, selected, Modifier.size(if (compact) 33.dp else 39.dp))

            val amountColor = if (selected) colors.primary else colors.onSurface
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = textGap, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = cell.address.sotTitle(),
                    style = if (compact) styles.detailStrong else styles.listTitle,
                    color = colors.onSurface,
                )
                Text(
                    text = formatAddress(cell.address.address, if (compact) 5 else 7),
                    style = styles.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }

            BasicText(
                text = cell.amount,
                modifier = Modifier.widthIn(max = amountWidth),
                style = styles.bodySmall.copy(color = amountColor, textAlign = TextAlign.End),
                autoSize = PreferSingleLine(maxFontSize = if (compact) 13.sp else 15.sp, minFontSize = 11.sp),
            )

            Box {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.wallet_sots_receive_asset, token.tokenName)) },
                        onClick = {
                            menu = false
                            onReceive()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.wallet_sots_request_aml)) },
                        onClick = {
                            menu = false
                            amlInfo = true
                        },
                    )
                    if (!cell.isMain) {
                        HorizontalDivider(Modifier.padding(horizontal = 8.dp))
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.wallet_sots_replace_address)) },
                            onClick = {
                                menu = false
                                confirmReplace = true
                            },
                        )
                    }
                }
            }
        }
    }

    if (confirmReplace && !cell.isMain) {
        AlertDialogWidget(
            onDismissRequest = { confirmReplace = false },
            onConfirmation = {
                confirmReplace = false
                onReplace()
            },
            dialogTitle = stringResource(R.string.wallet_sots_replace_title, (cell.index + 1).toString()),
            dialogText = stringResource(
                R.string.wallet_sots_replace_description,
                formatAddress(cell.address.address),
            ),
            textDismissButton = stringResource(R.string.wallet_sots_cancel),
            textConfirmButton = stringResource(R.string.wallet_sots_replace),
        )
    }

    if (amlInfo) {
        AlertDialogWidget(
            onDismissRequest = { amlInfo = false },
            onConfirmation = {
                amlInfo = false
                onAddressClick()
            },
            dialogTitle = stringResource(R.string.wallet_sots_aml_title),
            dialogText = stringResource(R.string.wallet_sots_aml_description),
            textDismissButton = stringResource(UiR.string.ui_action_close),
            textConfirmButton = stringResource(R.string.wallet_sots_go_to_history),
        )
    }
}

private val lightBadges = listOf(0xFF7244D7, 0xFF067956, 0xFFAC5207, 0xFF255FD8, 0xFF4A790B, 0xFF976205, 0xFF007584)
private val darkBadges = listOf(0xFFC7A5FF, 0xFF5EE2B0, 0xFFFFB979, 0xFF8ABAFF, 0xFFB2E779, 0xFFFFDC58, 0xFF65DDEA)

@Composable
private fun SotBadge(index: Int, selected: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val color = Color((if (colors.isGraphite) darkBadges else lightBadges)[index])
    val fill = colors.primary
    val ink = if (selected) colors.onPrimary else color

    Box(
        modifier
            .drawWithCache {
                val path = PathParser().parsePathString(
                    "M44 5Q50 1.5 56 5L87 23Q93 26.5 93 33.5V66.5Q93 73.5 87 77L56 95" +
                        "Q50 98.5 44 95L13 77Q7 73.5 7 66.5V33.5Q7 26.5 13 23Z",
                ).toPath()
                val stroke = Stroke(5f)

                onDrawBehind {
                    scale(size.width / 100f, size.height / 100f, Offset.Zero) {
                        if (selected) drawPath(path, fill) else drawPath(path, color, style = stroke)
                    }
                }
            }
            .sotDigit(index + 1, 0.43f) { ink },
    )
}
