package com.profpay.feature.auth.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

@Composable
fun SessionGate(
    unlocked: Boolean,
    challenge: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    // Не сохраняем разрешение в Bundle. После гибели процесса сначала требуется вход.
    var opened by remember { mutableStateOf(false) }
    if (unlocked && !opened) SideEffect { opened = true }

    if (opened || unlocked) {
        // Сохраняем граф, состояние форм и обработчики ActivityResult под защищённым окном.
        val mask = if (unlocked) Modifier else Modifier.drawWithContent { }.clearAndSetSemantics { }
        Box(Modifier.fillMaxSize().then(mask)) {
            content()
        }
    }

    if (!unlocked) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                securePolicy = SecureFlagPolicy.SecureOn,
            ),
        ) {
            Box(Modifier.fillMaxSize()) { challenge() }
        }
    }
}
