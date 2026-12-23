package com.profpay.feature.onboarding.presentation.recovery.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import kotlinx.coroutines.launch

@Composable
fun RecoveryVerificationScreen(
    address: String,
    checking: Boolean,
    error: String?,
    onSubmit: (String) -> Unit,
    onBack: () -> Unit,
) {
    val phrase = remember { RecoveryPhrase() }
    val messages = rememberWalletMessages()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { phrase.masked = true }
    DisposableEffect(phrase) { onDispose { phrase.clear() } }

    LaunchedEffect(error) {
        error?.let { messages.signal("Проверьте фразу", it, transient = true) }
    }

    Box(Modifier.fillMaxSize()) {
        RecoverWalletScreen(
            phrase = phrase,
            checking = checking,
            onPaste = {
                scope.launch {
                    val text = try {
                        clipboard
                            .getClipEntry()
                            ?.clipData
                            ?.getItemAt(0)
                            ?.text
                            ?.toString()
                    } catch (_: SecurityException) {
                        null
                    }

                    if (text.isNullOrBlank() || !phrase.paste(text)) {
                        messages.signal(
                            "Не удалось вставить",
                            "Проверьте содержимое буфера обмена",
                            transient = true,
                        )
                    }
                }
            },
            onBack = onBack,
            onSubmit = onSubmit,
            verificationAddress = "Проверка ${address.take(7)}…${address.takeLast(6)}",
        )

        WalletMessageHost(messages, Modifier.align(Alignment.TopCenter).statusBarsPadding())
    }
}
