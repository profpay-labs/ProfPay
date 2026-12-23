package com.profpay.core.ui.components.connection

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.components.custom.ErrorSignal
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.signalTransition

@Composable
fun ConnectionSignal(
    status: ConnectionStatus?,
    reason: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = status?.let { it to reason },
        modifier = modifier.widthIn(max = 500.dp),
        contentAlignment = Alignment.BottomCenter,
        transitionSpec = { signalTransition() },
        label = "Проверка связи",
    ) { alert ->
        val (problem, context) = alert ?: return@AnimatedContent
        var checking by remember { mutableStateOf(false) }

        val explanation = context ?: (
            problem.message +
                " Балансы и история обновятся после подключения. Сохранённые адреса и сид-фраза доступны без сети."
        )

        ErrorSignal(
            title = problem.title,
            message = explanation,
            icon = problem.icon,
            onDismiss = onDismiss,
            action = SignalAction("Проверить связь", onClick = {
                if (!checking && status == problem) {
                    checking = true
                    onDismiss()
                    onRetry()
                }
            }, retry = true),
        )
    }
}
