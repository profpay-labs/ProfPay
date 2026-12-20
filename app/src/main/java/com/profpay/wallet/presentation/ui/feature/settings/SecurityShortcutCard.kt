package com.profpay.wallet.presentation.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite

internal class SecurityShortcutColors(
    val background: Brush,
    val title: Color,
    val detail: Color,
)

internal val ColorScheme.accentShortcut: SecurityShortcutColors
    get() = if (isGraphite) {
        SecurityShortcutColors(
            Brush.linearGradient(0f to Color(0xFF16322F), 0.7f to Color(0xFF205146), 1f to Color(0xFF287865)),
            Color(0xFFF0FFF9),
            Color(0xFFC0EFDF),
        )
    } else {
        SecurityShortcutColors(
            Brush.linearGradient(0f to Color(0xFF112E88), 0.7f to Color(0xFF2052D0), 1f to Color(0xFF5084FF)),
            Color.White,
            Color(0xFFE3EEFF),
        )
    }

internal val ColorScheme.softShortcut: SecurityShortcutColors
    get() = if (isGraphite) {
        SecurityShortcutColors(
            Brush.linearGradient(listOf(Color(0xFF2D3F3D), Color(0xFF23312F))),
            Color(0xFFEBFFF6),
            Color(0xFFB8E4D6),
        )
    } else {
        SecurityShortcutColors(
            Brush.linearGradient(listOf(Color(0xFFE4ECFF), Color(0xFFC6DAFF))),
            Color(0xFF123372),
            Color(0xFF365387),
        )
    }

@Composable
internal fun SecurityShortcutCard(
    title: String,
    description: String,
    colors: SecurityShortcutColors,
    inline: Boolean,
    modifier: Modifier = Modifier,
    compactTitle: Boolean = false,
    illustration: @Composable (Modifier) -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val inset = if (inline) 12.dp else 14.dp
    val artWidth = if (compactScreenHeight) 76.dp else 96.dp

    Box(modifier.background(colors.background).padding(horizontal = inset, vertical = 13.dp)) {
        @Composable
        fun Caption(modifier: Modifier) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = if (inline || compactTitle) 1 else 2,
                    color = colors.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = if (compactTitle) 16.sp else 17.sp,
                )

                Text(
                    text = description,
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.detail,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        if (inline && fontScale <= 1.5f) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                illustration(Modifier.width(64.dp))
                Caption(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                illustration(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(end = 8.dp)
                        .width(artWidth),
                )

                Caption(Modifier.widthIn(max = 127.dp * fontScale))
            }
        }

        Icon(
            painter = painterResource(R.drawable.pp_forward),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopEnd).size(19.dp).rotate(-45f),
            tint = colors.title.copy(alpha = 0.88f),
        )
    }
}
