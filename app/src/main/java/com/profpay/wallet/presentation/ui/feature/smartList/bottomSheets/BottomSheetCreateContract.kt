package com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.sendAssetBackdrop
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.smartcontract.EstimateResourcePriceResult
import java.math.BigDecimal
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateContractSheet(
    quote: EstimateResourcePriceResult,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val dark = MaterialTheme.colorScheme.isGraphite
    var closing by remember { mutableStateOf(false) }

    val commission = remember(quote) {
        quote.commission.takeIf { it > 0 && !quote.isLoading }?.toBigInteger()?.toTokenAmount()
    }

    fun close(confirm: Boolean) {
        if (closing || !sheet.isVisible) return
        closing = true

        if (confirm && commission != null) onConfirm(commission)

        scope.launch {
            try {
                sheet.hide()
            } finally {
                // Отмена анимации не должна оставлять подтверждённое окно на экране.
                onDismiss()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!closing) onDismiss() },
        sheetState = sheet,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 10.dp),
        shape = RectangleShape,
        containerColor = Color.Transparent,
        scrimColor = if (dark) Color(0x8A01070C) else Color(0x700A142D),
        dragHandle = null,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        // У панели своё окно, поэтому защита основной Activity здесь недостаточна.
        val root = LocalView.current.rootView
        DisposableEffect(root) {
            val previous = root.filterTouchesWhenObscured
            root.filterTouchesWhenObscured = true
            onDispose { root.filterTouchesWhenObscured = previous }
        }

        CreateContractContent(
            commission = commission,
            loading = quote.isLoading,
            onRetry = { if (!closing) onRetry() },
            onClose = { close(confirm = false) },
            onConfirm = { close(confirm = true) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = insets.calculateTopPadding() + 6.dp, bottom = insets.calculateBottomPadding() + 6.dp)
                .clip(RoundedCornerShape(28.dp))
                .sendAssetBackdrop(dark),
        )
    }
}
