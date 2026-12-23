package com.profpay.wallet.presentation.ui.components.custom

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun ErrorCrystal(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val pink = if (dark) Color(0xFFFF9F9E) else Color(0xFFFFB7BD)
    val coral = if (dark) Color(0xFFFF878F) else Color(0xFFFF6A75)
    val light = if (dark) Color(0xFFFFD5D8) else Color(0xFFFFEDEF)
    val red = Color(0xFFFF495C)
    val ruby = Color(0xFFBF193B)

    Box(
        modifier = modifier.size(172.dp, 129.dp).drawWithCache {
            val face = PathParser()
                .parsePathString(
                    "M-23 -45H23Q28 -45 31 -40L52 -5Q55 0 52 5L31 40Q28 45 23 45H-23Q-28 45-31 40" +
                        "L-52 5Q-55 0-52-5L-31-40Q-28-45-23-45Z",
                ).toPath()
            val side = PathParser()
                .parsePathString(
                    "M-53.5 0V9Q-53.5 12-52 14L-31 49Q-28 54-23 54H23Q28 54 31 49L52 14Q53.5 12 53.5 9V0Z",
                ).toPath()
            val facets = PathParser()
                .parsePathString(
                    "M-51 -3L-30-39Q-27-44-21-44H6L-33 33ZM15 -44H24L-21 44H-26L-28 41Z",
                ).toPath()
            val spark = PathParser()
                .parsePathString(
                    "M0-8Q1-1 7 0Q1 1 0 8Q-1 1-7 0Q-1-1 0-8Z",
                ).toPath()

            val gloss = Brush.linearGradient(listOf(pink, coral, red, ruby), Offset(-37f, -45f), Offset(32f, 45f))
            val edge = Brush.horizontalGradient(
                0f to ruby, .06f to coral, .22f to red, .25f to light, .29f to pink,
                .42f to red, .68f to ruby, .75f to coral, .77f to light, .81f to coral, 1f to ruby,
                startX = -54f, endX = 54f,
            )
            val shadow = Brush.radialGradient(listOf(ruby.copy(.29f), Color.Transparent), Offset.Zero, 65f)

            onDrawBehind {
                translate(center.x, center.y) {
                    scale(minOf(size.width / 200f, size.height / 150f), pivot = Offset.Zero) {
                        translate(0f, 61f) {
                            scale(1f, .14f, Offset.Zero) {
                                drawOval(shadow, Offset(-65f, -65f), Size(130f, 130f))
                            }
                        }
                        repeat(3) { index ->
                            scale(1.19f + .18f * index, pivot = Offset.Zero) {
                                drawPath(face, coral.copy(.32f - index * .09f), style = Stroke(.9f))
                            }
                        }

                        drawPath(side, edge)
                        drawPath(side, pink, style = Stroke(1.4f))
                        drawPath(face, gloss)
                        drawPath(face, light, style = Stroke(2f))
                        scale(.915f, pivot = Offset.Zero) {
                            drawPath(face, Color.White.copy(.46f), style = Stroke(1.2f))
                        }
                        drawPath(facets, Color.White.copy(.18f))

                        translate(-79f, -25f) { drawPath(spark, coral) }
                        translate(67f, 32f) { scale(.8f, Offset.Zero) { drawPath(spark, coral) } }
                        translate(58f, -48f) { scale(.6f, Offset.Zero) { drawPath(spark, coral) } }
                        drawCircle(coral, 2f, Offset(-65f, 29f))
                        drawCircle(coral, 2f, Offset(80f, -12f))
                        drawCircle(coral, 1.7f, Offset(-59f, -41f))
                    }
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(44.dp), Color.White)
    }
}
