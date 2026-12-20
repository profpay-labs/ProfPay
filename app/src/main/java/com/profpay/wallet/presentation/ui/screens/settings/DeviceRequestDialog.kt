package com.profpay.wallet.presentation.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.profpay.data.user.dto.PendingProfileDevice
import com.profpay.data.user.dto.ProfileProtectionStatus
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.DialogBackgroundBlur
import com.profpay.wallet.presentation.ui.components.custom.SwipeStyle
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun DeviceRequestDialog(
    request: PendingProfileDevice,
    protection: ProfileProtectionStatus,
    busy: Boolean,
    onDismiss: () -> Unit,
    openDevices: (() -> Unit)? = null,
    decide: (Boolean) -> Unit,
) {
    val merging = request.mergeToken != null
    val compact = merging && LocalConfiguration.current.screenHeightDp < 660
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    var review by remember { mutableStateOf(false) }

    if (!visible.targetState && visible.isIdle) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    if (review) {
        DeviceRequestReview(request, protection, busy, onBack = { review = false }, decide = decide)
        return
    }

    val close = { visible.targetState = false }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        DialogBackgroundBlur()

        val view = LocalView.current
        LaunchedEffect(view) { view.filterTouchesWhenObscured = true }

        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(190)) + scaleIn(tween(260), initialScale = .94f) +
                slideInVertically(tween(260)) { it / 30 },
            exit = fadeOut(tween(145)) + scaleOut(tween(145), targetScale = .96f),
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 13.dp, vertical = 10.dp)
                    .widthIn(max = 394.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    RouteHeader(merging, compact, close)
                    RequestDetails(
                        request = request,
                        protection = protection,
                        openDevices = openDevices,
                        compact = compact,
                        enabled = !busy && visible.targetState && visible.isIdle,
                        onReview = { review = true },
                        decide = decide,
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteHeader(merging: Boolean, compact: Boolean, close: () -> Unit) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val gradient = if (dark) {
        listOf(Color(0xFF0B4644), Color(0xFF138773))
    } else {
        listOf(Color(0xFF1945B7), Color(0xFF417EFF))
    }

    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(gradient))) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = if (compact) 3.dp else 14.dp, bottom = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!compact) {
                Row(
                    modifier = Modifier.padding(horizontal = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.pp_clock), null, Modifier.size(16.dp), tint = Color.White)
                    Text(
                        "Ожидает разрешения",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            RouteIllustration(merging, compact)
        }

        IconButton(onClick = close, modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)) {
            Icon(
                painterResource(R.drawable.pp_close),
                contentDescription = "Закрыть",
                modifier = Modifier.size(27.dp).background(Color.White.copy(alpha = .14f), CircleShape).padding(6.dp),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun RouteIllustration(merging: Boolean, compact: Boolean) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val art = when {
        merging && dark -> R.drawable.pp_merge_route_mint
        merging -> R.drawable.pp_merge_route_blue
        dark -> R.drawable.pp_signin_route_mint
        else -> R.drawable.pp_signin_route_blue
    }

    val width = when {
        compact -> 180.dp
        merging && LocalConfiguration.current.screenHeightDp < 700 -> 206.dp
        else -> 278.dp
    }

    val motion = rememberInfiniteTransition(label = "DeviceRoute")
    val phase by motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing)),
        label = "DeviceToProfile",
    )

    Image(
        painterResource(art),
        contentDescription = null,
        modifier = Modifier
            .widthIn(max = width)
            .fillMaxWidth()
            .aspectRatio(278f / 101f)
            .drawBehind {
                // Координаты центров и шаг пунктира заданы в системе координат иллюстрации.
                val unit = size.width / 278f
                val y = 51f * unit

                val start = Offset(79f * unit, y)
                val center = Offset(139f * unit, y)
                val end = Offset(199f * unit, y)
                val dashes = PathEffect.dashPathEffect(floatArrayOf(2f * unit, 7f * unit), (1f - phase) * 27f * unit)

                fun connect(from: Offset, to: Offset) {
                    drawLine(
                        color = Color(0xFFFFEDC5),
                        start = from,
                        end = to,
                        strokeWidth = 2.7f * unit,
                        cap = StrokeCap.Round,
                        pathEffect = dashes,
                    )
                }

                if (merging) {
                    connect(start, center)
                    connect(end, center)
                } else {
                    connect(start, end)
                }
            },
    )
}

@Composable
private fun RequestDetails(
    request: PendingProfileDevice,
    protection: ProfileProtectionStatus,
    openDevices: (() -> Unit)?,
    compact: Boolean,
    enabled: Boolean,
    onReview: () -> Unit,
    decide: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val merging = request.mergeToken != null
    val action = if (merging) "Объединить профили" else "Разрешить вход"

    val insets = if (compact) {
        PaddingValues(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 2.dp)
    } else {
        PaddingValues(start = 17.dp, end = 17.dp, top = 17.dp, bottom = 7.dp)
    }

    Column(
        modifier = Modifier.padding(insets),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "$action?",
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontSize = 21.5.sp,
            textAlign = TextAlign.Center,
        )

        if (merging) {
            MergeRequestDetails(request, protection.hasRecoveryFile, openDevices, compact)
        } else {
            LoginRequestDetails(request)
        }

        SwipeToConfirm(
            enabled = enabled && (!merging || !request.mergeTarget.isNullOrBlank()),
            label = action,
            actionDescription = action,
            onConfirm = { decide(true) },
            onAccessibleConfirm = onReview,
            modifier = Modifier.padding(top = if (compact) 8.dp else 15.dp),
            style = SwipeStyle.CompactPrimary,
        )

        TextButton(onClick = { decide(false) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text("Отклонить запрос", color = colors.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LoginRequestDetails(request: PendingProfileDevice) {
    val colors = MaterialTheme.colorScheme

    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) {
                append(request.model?.takeIf(String::isNotBlank) ?: "Устройство Android")
            }
            append(" получит доступ к вашему профилю ProfPay.")
        },
        modifier = Modifier.padding(top = 7.dp, bottom = 14.dp),
        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
        color = colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    )

    LoginFacts(
        timeLabel = "Запрос",
        time = request.createdAt,
        place = devicePlace(request.city, request.country),
        ip = request.ip,
    )
}
