package com.profpay.wallet.presentation.ui.connection

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.wallet.R

private val amber = Color(0xFFFFDA98)
private val ink = Color(0xFF131D2E)

@Composable
internal fun ConnectionCapsule(modifier: Modifier = Modifier, compact: Boolean = false) {
    val connection = LocalConnection.current
    val issue = connection.issue
    val expanded = remember(issue) { MutableTransitionState(false) }

    AnimatedVisibility(
        visible = issue != null,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.88f),
        exit = fadeOut() + scaleOut(targetScale = 0.88f),
    ) {
        val firstIssue = remember { issue }
        val shown = issue ?: firstIssue ?: return@AnimatedVisibility

        Box {
            StatusChip(shown, compact = compact) {
                if (connection.profile != null) connection.details() else expanded.targetState = true
            }

            if (issue != null && connection.profile == null && (expanded.currentState || expanded.targetState)) {
                val offset = with(LocalDensity.current) { 50.dp.roundToPx() }
                Popup(
                    alignment = Alignment.TopEnd,
                    offset = IntOffset(0, offset),
                    onDismissRequest = { expanded.targetState = false },
                    properties = PopupProperties(focusable = true),
                ) {
                    val origin = TransformOrigin(1f, 0f)
                    AnimatedVisibility(
                        visibleState = expanded,
                        enter = fadeIn() + scaleIn(initialScale = .92f, transformOrigin = origin),
                        exit = fadeOut() + scaleOut(targetScale = .94f, transformOrigin = origin),
                    ) {
                        ConnectionPanel(shown) {
                            expanded.targetState = false
                            connection.retry()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionPanel(issue: ConnectionIssue, retry: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = ink, shadowElevation = 12.dp) {
        Column(
            Modifier.width(280.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(issue.title, color = amber, style = MaterialTheme.typography.titleSmall)
            Text(
                issue.message + " После подключения данные обновятся автоматически.",
                color = Color(0xFFE3EAF7),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = retry,
                modifier = Modifier.fillMaxWidth().background(Color.White.copy(0.1f), RoundedCornerShape(13.dp)),
            ) {
                Icon(painterResource(R.drawable.pp_refresh), null, Modifier.size(17.dp), Color.White)
                Text("Проверить связь", Modifier.padding(start = 7.dp), color = Color.White)
            }
        }
    }
}

@Composable
internal fun StatusChip(
    issue: ConnectionIssue,
    compact: Boolean = false,
    prism: Boolean = false,
    onClick: () -> Unit,
) {
    val label = when (issue) {
        ConnectionIssue.Internet -> "Офлайн"
        ConnectionIssue.Server -> "Нет связи"
        ConnectionIssue.Tron -> "TRON"
        ConnectionIssue.Profile -> "Профиль"
    }

    Box(
        Modifier.sizeIn(minWidth = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = issue.title, onClick = onClick)
            .heightIn(min = if (prism) 34.dp else 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.background(if (prism) ink.copy(alpha = 0.64f) else ink, CircleShape)
                .padding(horizontal = if (compact) 9.dp else 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val profile = LocalConnection.current.profile
            if (profile != null) {
                ProfileStatusIcon(profile, amber, Modifier.size(17.dp), if (compact) issue.title else null)
            } else {
                Icon(painterResource(issue.icon), if (compact) issue.title else null, Modifier.size(17.dp), amber)
            }
            if (!compact) {
                Text(label, color = if (prism) amber else Color.White, style = MaterialTheme.typography.labelMedium)
                Icon(
                    painterResource(if (prism) R.drawable.pp_right else R.drawable.pp_down),
                    null, Modifier.size(13.dp), if (prism) amber else Color(0xFFC6CFDC),
                )
            }
        }
    }
}
