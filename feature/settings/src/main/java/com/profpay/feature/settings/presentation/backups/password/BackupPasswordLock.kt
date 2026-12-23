package com.profpay.feature.settings.presentation.backups.password

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite

internal enum class BackupLockState { Creating, Confirmed, Locked, Opening }

@Composable
internal fun BackupPasswordLock(state: BackupLockState, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val transition = updateTransition(state, label = "Замок резервной копии")
    val checkOpacity = transition.animateFloat({ tween(300) }, label = "Подтверждение пароля") {
        if (it == BackupLockState.Confirmed) 1f else 0f
    }
    val lift = transition.animateFloat({ tween(300) }, label = "Высота дужки") {
        if (it == BackupLockState.Creating) -7f else 0f
    }
    val angle = transition.animateFloat({ tween(360) }, label = "Поворот дужки") {
        if (it == BackupLockState.Opening) -24f else 0f
    }

    Spacer(
        modifier.aspectRatio(136f / 146f).drawWithCache {
            val light = if (dark) Color(0xFFEDFFF8) else Color(0xFFF5FAFF)
            val sky = if (dark) Color(0xFFBFFFE9) else Color(0xFFDAE8FF)
            val rim = if (dark) Color(0xFF87DDBF) else Color(0xFFABCAFF)
            val accent = if (dark) Color(0xFF3DA88C) else Color(0xFF4777E6)
            val ink = if (dark) Color(0xFF115340) else Color(0xFF123996)

            fun path(data: String) = PathParser().parsePathString(data).toPath()

            val metal = Brush.linearGradient(listOf(rim, light, sky, light, rim), Offset(-23f, -64f), Offset(23f, -54f))
            val front = Brush.linearGradient(listOf(light, sky, rim), Offset(-23f, -42f), Offset(23f, 42f))
            val side = Brush.linearGradient(listOf(rim, accent), Offset(-38f, -42f), Offset(-20f, 38f))
            val shackle = path("M-23-21V-41a23 23 0 1 1 46 0v22")
            val glint = path("M-26-33V-41a26 26 0 0 1 46-17")
            val shell = path(
                "M-6-40Q0-43 6-40L32-25Q38-22 38-15V15Q38 22 32 25L6 40Q0 43-6 40L-32 25Q-38 22-38 15V-15Q-38-22-32-25Z",
            )
            val reflection = path("M-36 10V-15Q-36-20-30-24L-7-37Q0-41 7-37L27-25Z")
            val keyhole = path("M-3.2 1.4a6 6 0 1 1 6.4 0l1 7.3q0 1.6-1.8 1.6H-2q-2.1 0-2.1-1.7Z")
            val check = path("M-11 0l7 7L11-8")
            val sparks = path("M113 20l2 8 8 2-8 2-2 8-2-8-8-2 8-2ZM17 95l2 5 5 2-5 2-2 5-2-5-5-2 5-2Z")
            val stroke = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round)

            onDrawBehind {
                scale(size.width / 136f, pivot = Offset.Zero) {
                    for (radius in 53..67 step 7) {
                        drawCircle(sky, radius.toFloat(), Offset(68f, 75f), alpha = .26f, style = Stroke(.8f))
                    }

                    translate(67f, 89f) {
                        rotate(9f, Offset.Zero) {
                            translate(top = lift.value) {
                                rotate(angle.value, Offset(-23f, -25f)) {
                                    drawPath(shackle, ink, style = Stroke(14f, cap = StrokeCap.Round))
                                    drawPath(shackle, metal, style = Stroke(11f, cap = StrokeCap.Round))
                                    drawPath(glint, light, style = Stroke(2.1f, cap = StrokeCap.Round))
                                }
                            }

                            translate(5f, 4f) {
                                drawPath(shell, side)
                                drawPath(shell, rim, style = Stroke(2f))
                            }
                            drawPath(shell, front)
                            drawPath(shell, light, style = Stroke(2.5f))
                            drawPath(reflection, light, alpha = .72f)

                            scale(.68f, Offset.Zero) { drawPath(shell, accent, alpha = .7f, style = Stroke(1.6f)) }
                            scale(.53f, Offset.Zero) { drawPath(shell, light, alpha = .85f) }

                            drawPath(keyhole, ink, alpha = 1f - checkOpacity.value)
                            drawPath(check, ink, alpha = checkOpacity.value, style = stroke)
                        }
                    }

                    drawPath(sparks, light)
                }
            }
        },
    )
}
