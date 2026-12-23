package com.profpay.wallet.presentation.ui.components.custom

import StackedSnackbarHost
import StackedSnakbarHostState
import android.content.ClipData
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import rememberStackedSnackbarHostState

internal class WalletError(
    val title: String,
    val message: String,
    val critical: Boolean,
    @param:DrawableRes val icon: Int,
    val action: SignalAction? = null,
    val transient: Boolean = false,
)

class WalletMessages internal constructor(
    internal val notices: StackedSnakbarHostState,
    internal val successes: SuccessCapsules,
    private val scope: CoroutineScope,
) {
    private val errors = mutableStateListOf<WalletError>()
    private var copyNotice: Job? = null

    // Результат остаётся на экране после закрытия шторки, но не переживает уход с экрана.
    fun success(text: String, onOpen: (() -> Unit)? = null) {
        scope.launch { successes.state.showSuccess(text, onOpen) }
    }

    suspend fun copy(clipboard: Clipboard, clip: ClipData, confirmation: String) {
        try {
            clipboard.setClipEntry(clip.toClipEntry())
            // Не накапливаем одинаковые подсказки за действием «Открыть» для PDF.
            copyNotice?.cancel()
            copyNotice = scope.launch { successes.state.showSuccess(confirmation) }
        } catch (_: SecurityException) {
            signal("Не удалось скопировать", "Нет доступа к буферу обмена.", transient = true)
        }
    }

    suspend fun info(title: String, message: String, actionLabel: String) {
        notices.showInfoSnackbar(title, message, actionLabel)
    }

    // Новая подсказка не должна закрывать критическую ошибку.
    internal val current get() = errors.lastOrNull { it.critical } ?: errors.lastOrNull()

    fun critical(title: String, message: String) {
        push(WalletError(title, message, critical = true, icon = R.drawable.pp_ui_error_mark))
    }

    fun signal(
        title: String,
        message: String,
        @DrawableRes icon: Int = R.drawable.pp_ui_error_hex,
        action: SignalAction? = null,
        transient: Boolean = false,
    ) {
        push(WalletError(title, message, critical = false, icon, action, transient))
    }

    private fun push(error: WalletError) {
        errors.removeAll { it.title == error.title && it.message == error.message && it.critical == error.critical }
        errors.add(error)
    }

    internal fun dismiss(error: WalletError): Boolean = errors.remove(error)
}

@Composable
fun rememberWalletMessages(): WalletMessages {
    val notices = rememberStackedSnackbarHostState()
    val successes = LocalSuccessHost.current ?: remember { SuccessCapsules() }
    val scope = rememberCoroutineScope()
    return remember(notices, successes, scope) { WalletMessages(notices, successes, scope) }
}

@Composable
fun WithWalletMessages(content: @Composable (WalletMessages) -> Unit) {
    val messages = rememberWalletMessages()
    Box(Modifier.fillMaxSize()) {
        content(messages)
        WalletMessageHost(messages, Modifier.align(Alignment.BottomCenter))
    }
}

fun AnimatedContentTransitionScope<*>.signalTransition(): ContentTransform =
    (slideInVertically(tween(240)) { it / 3 } + fadeIn(tween(190)))
        .togetherWith(slideOutVertically(tween(160)) { it / 4 } + fadeOut(tween(150)))
        .using(null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletMessageHost(messages: WalletMessages, modifier: Modifier = Modifier) {
    val current = messages.current
    val position = modifier.walletNavigationPadding().imePadding().padding(bottom = 16.dp)

    if (LocalSuccessHost.current == null) {
        Box(Modifier.fillMaxSize()) {
            SuccessCapsuleHost(messages.successes, Modifier.align(Alignment.TopCenter))
        }
    }

    if (current == null) {
        StackedSnackbarHost(hostState = messages.notices, modifier = position.padding(horizontal = 8.dp))
    }

    if (current != null && current.critical) {
        key(current) {
            PrismError(
                title = current.title,
                message = current.message,
                actionLabel = "Понятно",
                onAction = { messages.dismiss(current) },
                onDismiss = { messages.dismiss(current) },
            )
        }
        return
    }

    AnimatedContent(
        targetState = current,
        modifier = position.padding(horizontal = 16.dp).widthIn(max = 500.dp),
        contentAlignment = Alignment.BottomCenter,
        transitionSpec = { signalTransition() },
        label = "Сообщение об ошибке",
    ) { error ->
        if (error == null) return@AnimatedContent

        val swipe = rememberSwipeToDismissBoxState()
        LaunchedEffect(swipe.currentValue) {
            if (swipe.currentValue != SwipeToDismissBoxValue.Settled) messages.dismiss(error)
        }

        if (error.transient) {
            val accessibility = LocalAccessibilityManager.current
            LaunchedEffect(error) {
                val duration = accessibility?.calculateRecommendedTimeoutMillis(
                    4_000L, containsIcons = true, containsText = true, containsControls = true,
                ) ?: 4_000L
                delay(duration)
                messages.dismiss(error)
            }
        }

        SwipeToDismissBox(state = swipe, backgroundContent = {}) {
            ErrorSignal(
                title = error.title,
                message = error.message,
                icon = error.icon,
                onDismiss = { messages.dismiss(error) },
                action = error.action?.let { action ->
                    SignalAction(action.label, onClick = {
                        if (messages.current === error && messages.dismiss(error)) action.onClick()
                    }, retry = action.retry)
                },
            )
        }
    }
}
