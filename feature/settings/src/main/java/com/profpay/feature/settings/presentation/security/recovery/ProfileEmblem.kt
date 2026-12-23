package com.profpay.feature.settings.presentation.security.recovery

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.domain.user.model.ProfileRestoreState
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun ProfileEmblem(state: ProfileRestoreState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite
    val ice = if (dark) Color(0xFFCAFFEF) else Color(0xFFDEEFFF)
    val glass = if (dark) Color(0xFF48BDA0) else Color(0xFF659AFF)
    val depth = if (dark) Color(0xFF09745D) else Color(0xFF2655D9)
    val shade = if (dark) Color(0xFF063D36) else Color(0xFF0C277E)

    Box(
        modifier = modifier.size(132.dp, 107.dp).drawWithCache {
            val face = PathParser()
                .parsePathString(
                    "M-19 -39H19Q23 -39 26 -34L44 -5Q47 0 44 5L26 34Q23 39 19 39H-19Q-23 39 -26 34" +
                        "L-44 5Q-47 0 -44 -5L-26 -34Q-23 -39 -19 -39Z",
                ).toPath()
            val edge = PathParser()
                .parsePathString(
                    "M-45.5 0V9Q-45.5 12 -44 14L-26 43Q-23 48 -19 48H19Q23 48 26 43L44 14Q45.5 12 45.5 9V0Z",
                ).toPath()
            val shoulders = PathParser().parsePathString("M-17 17C-16 -4 16 -4 17 17Z").toPath()
            val enamel = Brush.linearGradient(listOf(glass, depth, shade), Offset(-34f, -39f), Offset(20f, 39f))
            val rim = Brush.horizontalGradient(
                0f to ice, .12f to glass, .22f to depth, .27f to ice, .63f to glass,
                .74f to ice, .81f to depth, 1f to ice,
                startX = -45f, endX = 45f,
            )

            onDrawBehind {
                translate(center.x, center.y) {
                    scale(minOf(size.width / 142f, size.height / 115f), pivot = Offset.Zero) {
                        scale(1.41f, pivot = Offset.Zero) { drawPath(face, colors.primaryContainer) }
                        scale(1.24f, pivot = Offset.Zero) {
                            drawPath(face, colors.primary.copy(.23f), style = Stroke(.9f))
                        }

                        drawPath(edge, rim)
                        drawPath(face, enamel)
                        drawPath(face, ice, style = Stroke(1.6f))

                        drawCircle(Color.White, 9f, Offset(0f, -11f))
                        drawPath(shoulders, Color.White)
                    }
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(state, Modifier.offset(x = 34.dp, y = 25.dp), label = "Статус профиля") { phase ->
            val fill = when (phase) {
                ProfileRestoreState.Restoring -> if (dark) Color(0xFF086955) else Color(0xFF164AD6)
                ProfileRestoreState.Offline -> Color(0xFF91500B)
                ProfileRestoreState.Failed, ProfileRestoreState.DeviceDenied, ProfileRestoreState.InvalidFile -> Color(0xFFC3344D)
                ProfileRestoreState.DeviceApproval -> Color(0xFF91500B)
                ProfileRestoreState.Restored -> Color(0xFF087A55)
            }

            Box(
                Modifier.size(34.dp).background(fill, CircleShape).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                ProfileStatusIcon(phase, Color.White, Modifier.size(21.dp))
            }
        }
    }
}

@Composable
fun ProfileStatusIcon(
    state: ProfileRestoreState,
    tint: Color,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val icon = when (state) {
        ProfileRestoreState.Restoring -> UiR.drawable.pp_ui_sync
        ProfileRestoreState.Offline -> UiR.drawable.pp_ui_offline
        ProfileRestoreState.Failed, ProfileRestoreState.DeviceDenied, ProfileRestoreState.InvalidFile -> UiR.drawable.pp_ui_profile_error
        ProfileRestoreState.DeviceApproval -> UiR.drawable.pp_ui_shield
        ProfileRestoreState.Restored -> UiR.drawable.pp_ui_check
    }
    val motion = if (state == ProfileRestoreState.Restoring) {
        val transition = rememberInfiniteTransition(label = "Проверка адресов")
        val angle = transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(3500, easing = LinearEasing)),
            label = "Вращение стрелок",
        )
        Modifier.graphicsLayer { rotationZ = angle.value }
    } else {
        Modifier
    }

    Icon(painterResource(icon), description, modifier.then(motion), tint)
}
