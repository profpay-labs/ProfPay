package com.profpay.feature.transfer.presentation.details.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.feature.transfer.R
import com.profpay.feature.transfer.presentation.components.TransactionSheet
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.detailStrong
import com.profpay.wallet.presentation.ui.theme.greenColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.profpay.core.ui.R as UiR

private val longDate = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag("ru"))
private val shortDate = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale.ROOT)

private enum class Field(
    @StringRes val title: Int,
) {
    Sender(R.string.details_sender),
    Receiver(R.string.transfer_recipient),
    Hash(R.string.details_hash),
}

@Composable
internal fun TransactionRoute(
    tx: Transaction,
    walletName: String?,
    onCopy: (String) -> Unit,
    onExplore: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var selected by rememberSaveable(tx.id) { mutableStateOf<Field?>(null) }
    val localTime = Instant.ofEpochMilli(tx.timestamp).atZone(ZoneId.systemDefault())
    val compact = LocalDensity.current.fontScale > 1.1f
    val isReceived = tx.receiverAddressId != null
    val link = "https://tronscan.org/#/transaction/${tx.txId}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(20.dp))
            .padding(start = 16.dp, end = 16.dp, top = 14.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = localTime.format(if (compact) shortDate else longDate),
                modifier = Modifier.align(Alignment.CenterVertically).padding(end = 6.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.detail,
            )
            TransferStatus(tx)
        }
        HorizontalDivider(color = colors.outlineVariant)

        Column(Modifier.padding(vertical = 8.dp)) {
            AddressRow(
                field = Field.Sender,
                address = tx.senderAddress,
                walletName = if (isReceived) null else walletName,
                onShow = { selected = Field.Sender },
                onCopy = onCopy,
            )
            AddressRow(
                field = Field.Receiver,
                address = tx.receiverAddress,
                walletName = if (isReceived) walletName else null,
                onShow = { selected = Field.Receiver },
                onCopy = onCopy,
            )
        }

        HorizontalDivider(color = colors.outlineVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).clickable { selected = Field.Hash }.padding(vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(stringResource(Field.Hash.title), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                val hash = tx.txId
                val shortHash = if (hash.length > 18) "${hash.take(9)}…${hash.takeLast(8)}" else hash
                Text(shortHash, style = MaterialTheme.typography.detail, fontFamily = FontFamily.Monospace)
            }

            TextButton(onClick = { onExplore(link) }) {
                Text("Tronscan", style = MaterialTheme.typography.labelMedium)
                Icon(painterResource(UiR.drawable.pp_ui_external), null, Modifier.padding(start = 5.dp).size(16.dp))
            }
            CopyButton(stringResource(R.string.details_copy_hash)) { onCopy(tx.txId) }
        }

        if (!isReceived) {
            HorizontalDivider(color = colors.outlineVariant)
            val fee = when (tx.status) {
                TransferOutcome.ONLY_MAIN.name, "Failed", TransferOutcome.FAILED.name -> stringResource(R.string.details_fee_not_charged)
                else -> "${tx.commission.toTokenAmount().tokenAmount()} TRX"
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.transfer_fee), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Text(fee, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    selected?.let { field ->
        val value = when (field) {
            Field.Sender -> tx.senderAddress
            Field.Receiver -> tx.receiverAddress
            Field.Hash -> tx.txId
        }
        val url = if (field == Field.Hash) link else "https://tronscan.org/#/address/$value"

        TransactionSheet(title = stringResource(field.title), onDismiss = { selected = null }) {
            SelectionContainer {
                Text(
                    text = value,
                    modifier = Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(14.dp)).padding(14.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            FilledTonalButton(
                onClick = {
                    selected = null
                    onCopy(value)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.details_copy))
            }
            Button(onClick = { onExplore(url) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.details_open_tronscan))
                Icon(painterResource(UiR.drawable.pp_ui_external), null, Modifier.padding(start = 7.dp).size(17.dp))
            }
        }
    }
}

@Composable
private fun TransferStatus(tx: Transaction) {
    val colors = MaterialTheme.colorScheme
    val (label, tint) = when (tx.status) {
        TransferOutcome.ONLY_MAIN.name -> stringResource(R.string.details_only_main) to colors.primary
        TransferOutcome.ONLY_COMMISSION.name -> stringResource(R.string.details_only_fee) to colors.error
        else -> when (tx.statusCode) {
            TransactionStatusCode.SUCCESS -> stringResource(R.string.details_processed) to colors.greenColor
            TransactionStatusCode.PENDING -> stringResource(R.string.details_processing) to colors.primary
            TransactionStatusCode.FAILED -> stringResource(R.string.details_error) to colors.error
            TransactionStatusCode.UNKNOWN -> stringResource(R.string.details_unknown) to colors.onSurfaceVariant
        }
    }

    Row(
        modifier = Modifier
            .background(tint.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (tx.statusCode == TransactionStatusCode.SUCCESS && tx.status != TransferOutcome.ONLY_COMMISSION.name) {
            Icon(painterResource(UiR.drawable.pp_ui_check), null, Modifier.size(15.dp), tint = tint)
        }
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun AddressRow(
    field: Field,
    address: String,
    walletName: String?,
    onShow: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sender = field == Field.Sender
    val label = stringResource(field.title)
    val connector = colors.primary.copy(alpha = 0.55f)

    Row(
        modifier = Modifier.fillMaxWidth().drawBehind {
            if (sender) {
                val x = 17.dp.toPx()
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                drawLine(connector, Offset(x, 48.dp.toPx()), Offset(x, size.height + 14.dp.toPx()), 1.dp.toPx(), pathEffect = dash)

                val tip = Offset(x, size.height - 8.dp.toPx())
                val delta = 4.dp.toPx()
                drawLine(connector, tip - Offset(delta, delta), tip, 1.5.dp.toPx())
                drawLine(connector, tip + Offset(delta, -delta), tip, 1.5.dp.toPx())
            }
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Top)
                .padding(top = 14.dp)
                .size(34.dp)
                .background(if (sender) colors.surfaceVariant else colors.primaryContainer, RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (sender) UiR.drawable.pp_ui_person else UiR.drawable.pp_ui_wallet),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (sender) colors.onSurfaceVariant else colors.primary,
            )
        }

        Column(
            modifier = Modifier.weight(1f).clickable(onClick = onShow).padding(start = 10.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val title = buildAnnotatedString {
                    append(label)
                    if (!walletName.isNullOrBlank()) {
                        append(" · ")
                        withStyle(SpanStyle(color = colors.onSurface)) { append(walletName) }
                    }
                }
                Text(
                    title,
                    modifier = Modifier.weight(1f, fill = false),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.detailStrong,
                )
                Icon(
                    painterResource(UiR.drawable.pp_ui_external),
                    contentDescription = null,
                    modifier = Modifier.padding(start = 5.dp).size(13.dp),
                    tint = colors.onSurfaceVariant,
                )
            }

            Text(
                text = address,
                style = MaterialTheme.typography.detail.copy(lineBreak = LineBreak.Heading),
                color = colors.onSurface,
                fontFamily = FontFamily.Monospace,
            )
        }

        CopyButton(stringResource(if (sender) R.string.details_copy_sender else R.string.details_copy_receiver)) {
            onCopy(address)
        }
    }
}

@Composable
private fun CopyButton(label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(UiR.drawable.pp_ui_copy), label, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
