package com.profpay.feature.settings.presentation.security.devices.notices

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.profpay.domain.user.model.LoginAlert
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.security.devices.components.LoginAlertSheet
import com.profpay.feature.settings.presentation.security.devices.components.devicePlace
import com.profpay.feature.settings.presentation.security.devices.components.loginTimeLabel
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun LoginAlertCapsule(
    alert: LoginAlert,
    busy: Boolean,
    onDismiss: () -> Unit,
    openDevices: () -> Unit,
    acknowledge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var reviewing by remember { mutableStateOf(false) }
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }

    if (!visible.targetState && visible.isIdle) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    if (reviewing) {
        LoginAlertSheet(alert, busy, onDismiss = { reviewing = false }, openDevices = openDevices, acknowledge = acknowledge)
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 11.dp, end = 11.dp, top = 57.dp, bottom = 12.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(190)) + slideInVertically(tween(280)) { -it / 3 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(170)) { -it / 3 },
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 436.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 12.dp,
            ) {
                Box {
                    CapsuleBody(alert, onReview = { if (visible.targetState) reviewing = true })

                    IconButton(onClick = { visible.targetState = false }, modifier = Modifier.align(Alignment.TopEnd)) {
                        val colors = MaterialTheme.colorScheme
                        Icon(
                            painterResource(UiR.drawable.pp_ui_close),
                            contentDescription = "Закрыть уведомление",
                            modifier = Modifier.size(26.dp).background(colors.surfaceContainerHigh, CircleShape).padding(6.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleBody(alert: LoginAlert, onReview: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val art = if (colors.isGraphite) R.drawable.pp_signin_notice_mint else R.drawable.pp_signin_notice_blue

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 15.dp, end = 15.dp, top = 11.dp, bottom = 9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.padding(end = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.pp_signin_login), null, Modifier.size(17.dp), tint = colors.primary)
            Text("Вход выполнен", color = colors.primary, style = MaterialTheme.typography.labelMedium)
            Text("· ${alert.at.loginTimeLabel()}", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(art), null, Modifier.size(47.dp, 54.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    alert.model?.takeIf(String::isNotBlank) ?: "Устройство Android",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    devicePlace(alert.city, alert.country),
                    modifier = Modifier.padding(top = 2.dp),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Устройство уже подключено",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        Button(
            onClick = onReview,
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (colors.isGraphite) Color(0xFF203B36) else Color(0xFFEAF1FF),
                contentColor = colors.primary,
            ),
        ) {
            Text("Проверить вход", style = MaterialTheme.typography.labelLarge)
            Icon(painterResource(UiR.drawable.pp_ui_forward), null, Modifier.padding(start = 9.dp).size(20.dp))
        }
    }
}
