package com.profpay.core.ui.components.layout

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import com.profpay.wallet.presentation.ui.theme.walletBackdrop

@Composable
fun CustomScaffoldWallet(
    modifier: Modifier = Modifier,
    messages: WalletMessages? = null,
    keyboardController: SoftwareKeyboardController? = null,
    focusManager: FocusManager? = null,
    headerHeight: Dp = 144.dp,
    content: @Composable ColumnScope.(bottomPadding: Float) -> Unit,
) {
    val bottomPadding = getBottomPadding()
    val dismissKeyboard = if (focusManager == null) {
        Modifier
    } else {
        Modifier.pointerInput(focusManager, keyboardController) {
            detectTapGestures {
                keyboardController?.hide()
                focusManager.clearFocus()
            }
        }
    }

    Box(modifier.fillMaxSize().walletBackdrop(headerHeight).then(dismissKeyboard)) {
        Column(Modifier.fillMaxSize()) {
            content(bottomPadding)
        }

        if (messages != null) {
            WalletMessageHost(messages, Modifier.align(Alignment.BottomCenter))
        }
    }
}
