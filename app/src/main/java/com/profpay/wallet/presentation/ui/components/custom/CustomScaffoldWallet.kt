package com.profpay.wallet.presentation.ui.components.custom

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.theme.walletBackdrop

// У прокручиваемых экранов этот отступ идёт после контента, чтобы список проходил под панелью.
internal val LocalBottomPadding = compositionLocalOf { 0f }

@Composable
fun getBottomPadding(): Float = LocalBottomPadding.current

// Общие экраны создания кошелька открываются и при первом запуске, и поверх вкладок.
@Composable
internal fun Modifier.walletNavigationPadding(): Modifier =
    windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = getBottomPadding().dp)))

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
