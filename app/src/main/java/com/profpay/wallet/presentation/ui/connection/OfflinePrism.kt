package com.profpay.wallet.presentation.ui.connection

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.wallet.R

@Composable
internal fun OfflinePrism(issue: ConnectionIssue, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val face = Path().apply {
                moveTo(-9f, -18f)
                lineTo(9f, -18f)
                quadraticTo(11f, -18f, 12.6f, -15.5f)
                lineTo(20f, -2.5f)
                quadraticTo(21.5f, 0f, 20f, 2.5f)
                lineTo(12.6f, 15.5f)
                quadraticTo(11f, 18f, 9f, 18f)
                lineTo(-9f, 18f)
                quadraticTo(-11f, 18f, -12.6f, 15.5f)
                lineTo(-20f, 2.5f)
                quadraticTo(-21.5f, 0f, -20f, -2.5f)
                lineTo(-12.6f, -15.5f)
                quadraticTo(-11f, -18f, -9f, -18f)
                close()
            }
            val edge = Path().apply {
                moveTo(-20.7f, 0f)
                lineTo(-20.7f, 6f)
                lineTo(-11f, 22f)
                lineTo(11f, 22f)
                lineTo(20.7f, 6f)
                lineTo(20.7f, 0f)
                lineTo(10f, 16f)
                lineTo(-10f, 16f)
                close()
            }
            val glass = Brush.linearGradient(
                0f to Color(0xEFFFFFFF), .40f to Color(0x70F4F7FF),
                .41f to Color(0x30FFFFFF), .54f to Color(0x66FFFFFF),
                .55f to Color(0x20FFFFFF), 1f to Color(0x3CD8E9FF),
                start = Offset(-18f, -17f),
                end = Offset(18f, 9f),
            )
            val honey = Brush.verticalGradient(listOf(Color(0xFFFFF8D8), Color(0xFFFFBF62)), -18f, 18f)
            val rim = Brush.horizontalGradient(
                listOf(Color.White, Color(0x44FFFFFF), Color(0xA6FFFFFF), Color(0x40FFFFFF), Color.White),
                -21f, 21f,
            )
            val positions = listOf(0 to -40, -34 to -20, 34 to -20, -34 to 20, 34 to 20, 0 to 40, 0 to 0)

            onDrawBehind {
                translate(center.x, center.y) {
                    scale(size.minDimension / 148f, pivot = Offset.Zero) {
                        drawContext.transform.rotate(-12f, Offset.Zero)
                        for (level in 0..2) {
                            scale(3.35f + level * .33f, pivot = Offset.Zero) {
                                drawPath(face, Color(0x39FFEDC4), style = Stroke(.19f))
                            }
                        }
                        for ((x, y) in positions) {
                            translate(x.toFloat(), y.toFloat()) {
                                drawPath(edge, rim)
                                drawPath(face, if (x == 0 && y == 0) honey else glass)
                                drawPath(face, Color(0xDDFFFFFF), style = Stroke(.95f))
                            }
                        }
                    }
                }
            }
        })
        val symbol = if (issue == ConnectionIssue.Profile) R.drawable.pp_person else issue.icon
        Icon(painterResource(symbol), null, Modifier.fillMaxWidth(0.165f), tint = Color(0xFF724115))
    }
}
