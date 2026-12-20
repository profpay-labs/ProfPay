package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.sendAssetBackdrop
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.sendAssetBaseColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.send.SendFromWalletViewModel
import com.profpay.wallet.presentation.viewmodel.wallet.send.TransferReview
import java.math.BigDecimal
import kotlinx.coroutines.launch

@Composable
internal fun BottomSheetTransferConfirmation(
    viewModel: SendFromWalletViewModel,
    review: TransferReview,
    rate: BigDecimal,
    onResult: (TransferUiEvent) -> Unit,
) {
    val event by viewModel.transferEvent.collectAsStateWithLifecycle()

    TransferReviewSheet(
        review = review,
        rate = rate,
        event = event,
        onDismiss = viewModel::closeReview,
        onConfirm = viewModel::onConfirmTransaction,
        onResult = onResult,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferReviewSheet(
    review: TransferReview,
    rate: BigDecimal,
    event: TransferUiEvent,
    onDismiss: () -> Unit,
    onConfirm: (TransferReview) -> Unit,
    onResult: (TransferUiEvent) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val currentEvent by rememberUpdatedState(event)
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || currentEvent != TransferUiEvent.Loading },
    )
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val insets = WindowInsets.safeDrawing.asPaddingValues()

    fun dismiss() {
        when (val shown = currentEvent) {
            TransferUiEvent.Idle -> onDismiss()
            TransferUiEvent.Loading -> return
            else -> onResult(shown)
        }
    }

    fun close() {
        if (closing || currentEvent == TransferUiEvent.Loading) return

        closing = true
        scope.launch {
            try {
                sheet.hide()
                if (!sheet.isVisible) dismiss()
            } finally {
                closing = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!closing) dismiss() },
        sheetState = sheet,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 10.dp),
        shape = RectangleShape,
        containerColor = Color.Transparent,
        scrimColor = if (dark) Color(0x8A01070C) else Color(0x700A142D),
        dragHandle = null,
        windowInsets = WindowInsets(0, 0, 0, 0),
        properties = ModalBottomSheetDefaults.properties(shouldDismissOnBackPress = false),
    ) {
        TransferSheetBackHandler(onBack = ::close)

        // У панели отдельное окно, защита Activity на него не распространяется.
        val root = LocalView.current.rootView
        DisposableEffect(root) {
            val previous = root.filterTouchesWhenObscured
            root.filterTouchesWhenObscured = true
            onDispose { root.filterTouchesWhenObscured = previous }
        }

        // Базовая заливка не зависит от слоя, который изменяет размер при переходе.
        val shape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = insets.calculateTopPadding() + 6.dp, bottom = insets.calculateBottomPadding() + 6.dp)
                .background(sendAssetBaseColor(dark), shape)
                .clip(shape)
                .testTag("transfer-sheet"),
        ) {
            Spacer(Modifier.matchParentSize().sendAssetBackdrop(dark))

            AnimatedContent(
                targetState = event,
                transitionSpec = {
                    (fadeIn(tween(240, 40)) togetherWith fadeOut(tween(180)))
                        .using(SizeTransform { _, _ -> tween(340) })
                },
                contentAlignment = Alignment.BottomCenter,
                label = "transferStage",
                modifier = Modifier.fillMaxWidth(),
            ) { stage ->
                if (stage == TransferUiEvent.Idle) {
                    TransferConfirmation(
                        review = review,
                        rate = rate,
                        enabled = currentEvent == TransferUiEvent.Idle && !closing,
                        onConfirm = { if (!closing && currentEvent == TransferUiEvent.Idle) onConfirm(review) },
                        onClose = ::close,
                    )
                } else {
                    val reveal = transition.animateFloat(
                        transitionSpec = { tween(470) },
                        label = "resultPrism",
                    ) { if (it == EnterExitState.Visible) 1f else 0f }

                    TransferProcessing(
                        review = review,
                        rate = rate,
                        event = stage,
                        reveal = { reveal.value },
                        onClose = ::close,
                    )
                }
            }
        }
    }
}

// Material 3 1.2.1 запоминает настройки окна при открытии и по «Назад» вызывает hide()
// в обход confirmValueChange. Проверяем текущее состояние до начала скрытия панели.
@Composable
private fun TransferSheetBackHandler(onBack: () -> Unit) {
    val view = LocalView.current
    val currentBack by rememberUpdatedState(onBack)

    DisposableEffect(view) {
        val listener = View.OnUnhandledKeyEventListener { _, event ->
            if (event.keyCode != KeyEvent.KEYCODE_BACK) return@OnUnhandledKeyEventListener false
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) currentBack()
            true
        }
        view.addOnUnhandledKeyEventListener(listener)
        onDispose { view.removeOnUnhandledKeyEventListener(listener) }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        DisposableEffect(view) {
            val dispatcher = view.findOnBackInvokedDispatcher()
            val callback = OnBackInvokedCallback { currentBack() }
            dispatcher?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
            onDispose { dispatcher?.unregisterOnBackInvokedCallback(callback) }
        }
    }
}
