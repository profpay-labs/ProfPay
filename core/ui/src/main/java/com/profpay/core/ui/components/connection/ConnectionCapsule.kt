package com.profpay.core.ui.components.connection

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
import com.profpay.core.ui.R

private val amber = Color(0xFFFFDA98)
private val ink = Color(0xFF131D2E)

@Composable
fun ConnectionCapsule(modifier: Modifier = Modifier, compact: Boolean = false) {
    val indicator = LocalConnectionIndicator.current
    val status = indicator?.status
    val expanded = remember(status) { MutableTransitionState(false) }

    AnimatedVisibility(
        visible = status != null,
        modifier = modifier,
        enter = fadeIn() + scaleIn(initialScale = 0.88f),
        exit = fadeOut() + scaleOut(targetScale = 0.88f),
    ) {
        val firstStatus = remember { status }
        val shown = status ?: firstStatus ?: return@AnimatedVisibility

        Box {
            StatusChip(shown, compact = compact) {
                val openProfile = indicator?.openProfile
                if (openProfile != null) {
                    openProfile()
                } else {
                    expanded.targetState = true
                }
            }

            if (indicator != null && indicator.openProfile == null &&
                (expanded.currentState || expanded.targetState)
            ) {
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
                            indicator.onRetry()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionPanel(status: ConnectionStatus, retry: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = ink, shadowElevation = 12.dp) {
        Column(
            Modifier.width(280.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(status.title, color = amber, style = MaterialTheme.typography.titleSmall)
            Text(
                status.message + " После подключения данные обновятся автоматически.",
                color = Color(0xFFE3EAF7),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = retry,
                modifier = Modifier.fillMaxWidth().background(Color.White.copy(0.1f), RoundedCornerShape(13.dp)),
            ) {
                Icon(painterResource(R.drawable.pp_ui_refresh), null, Modifier.size(17.dp), Color.White)
                Text("Проверить связь", Modifier.padding(start = 7.dp), color = Color.White)
            }
        }
    }
}

@Composable
fun StatusChip(
    status: ConnectionStatus,
    compact: Boolean = false,
    prism: Boolean = false,
    onClick: () -> Unit,
) {
    val profileIcon = LocalConnectionIndicator.current?.profileIcon

    Box(
        Modifier.sizeIn(minWidth = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = status.title, onClick = onClick)
            .heightIn(min = if (prism) 34.dp else 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.background(if (prism) ink.copy(alpha = 0.64f) else ink, CircleShape)
                .padding(horizontal = if (compact) 9.dp else 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val description = status.title.takeIf { compact }
            val iconSize = Modifier.size(17.dp)
            if (profileIcon != null) {
                profileIcon(amber, iconSize, description)
            } else {
                Icon(painterResource(status.icon), description, iconSize, amber)
            }

            if (!compact) {
                Text(
                    status.label,
                    color = if (prism) amber else Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
                Icon(
                    painterResource(if (prism) R.drawable.pp_ui_right else R.drawable.pp_ui_down),
                    null, Modifier.size(13.dp), if (prism) amber else Color(0xFFC6CFDC),
                )
            }
        }
    }
}
