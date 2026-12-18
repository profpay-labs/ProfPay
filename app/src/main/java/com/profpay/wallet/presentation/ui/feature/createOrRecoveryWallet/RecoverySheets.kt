package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import kotlinx.coroutines.launch

// Индекс соты может отличаться от индекса деривации. Архивные адреса остаются в данных для импорта.
internal fun RecoveryResult.Success.activeCellAddresses(): Map<Int, String> {
    val slots = when (this) {
        is RecoveryResult.Success.Local -> addresses.associate { it.sotIndex.toInt() to it.address }
        is RecoveryResult.Success.Import -> addressData.addresses.associate { it.sotIndex.toInt() to it.address }
    }
    return slots.filterKeys { it >= 0 }.toSortedMap()
}

@Composable
internal fun RecoveryAddressesSheet(addresses: Map<Int, String>, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    RecoverySheet("Готово", onDismiss) { close ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Адреса кошелька",
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            IconButton(onClick = close) {
                Icon(painterResource(R.drawable.pp_close), "Закрыть", Modifier.size(22.dp), colors.onSurfaceVariant)
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.surface, RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp),
        ) {
            addresses.forEach { (slot, address) ->
                if (slot != 0) HorizontalDivider(color = colors.outlineVariant)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .padding(vertical = 8.dp)
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SeedIndex(slot + 1, Modifier.semantics { contentDescription = "Сота № ${slot + 1}" })
                    Text(
                        text = formatAddress(address, 6),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurface,
                    )
                    if (slot == 0) {
                        Text("Главная", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecoverySheet(
    action: String,
    onDismiss: () -> Unit,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun close() {
        scope.launch {
            sheet.hide()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        containerColor = MaterialTheme.colorScheme.background,
        scrimColor = Color(0x80040D27),
        tonalElevation = 0.dp,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            content(::close)
            SeedActionButton(action, onClick = ::close)
        }
    }
}
