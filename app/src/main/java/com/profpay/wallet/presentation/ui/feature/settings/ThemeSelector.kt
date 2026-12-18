package com.profpay.wallet.presentation.ui.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.getTextValueTheme
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel.Companion.THEME_DARK
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel.Companion.THEME_LIGHT
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel.Companion.THEME_SYSTEM

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemeSelector(current: Int, onDismiss: () -> Unit, onSelected: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Тема приложения", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.pp_close), "Закрыть", tint = colors.onSurfaceVariant)
                }
            }

            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (theme in listOf(THEME_LIGHT, THEME_DARK, THEME_SYSTEM)) {
                    val selected = theme == current

                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .selectable(selected, role = Role.RadioButton, onClick = { onSelected(theme) }),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemePreview(theme, selected)
                        Text(
                            text = getTextValueTheme(theme),
                            style = if (selected) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = "Системная тема меняется вместе с настройками устройства.",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ThemePreview(theme: Int, selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier.fillMaxWidth().height(68.dp).clip(shape).border(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) colors.primary else colors.outlineVariant,
            shape = shape,
        ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawSample(dark = theme == THEME_DARK)

            if (theme == THEME_SYSTEM) {
                val split = Path().apply {
                    moveTo(size.width * 0.55f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(size.width * 0.42f, size.height)
                    close()
                }

                clipPath(split) { drawSample(dark = true) }
            }
        }

        if (selected) {
            Icon(
                painterResource(R.drawable.pp_check),
                contentDescription = "Выбрано",
                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(19.dp)
                    .background(colors.primary, CircleShape).padding(3.dp),
                tint = colors.onPrimary,
            )
        }
    }
}

private fun DrawScope.drawSample(dark: Boolean) {
    val accent = if (dark) Color(0xFF8BF0CB) else Color(0xFF3162DD)
    val width = size.width
    val header = Size(width, 31.dp.toPx())

    drawRect(if (dark) Color(0xFF15191E) else Color(0xFFEEF2F9))
    if (dark) {
        drawRect(Color(0xFF182421), size = header)
    } else {
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF15348C), Color(0xFF3D69FF))), size = header)
    }

    drawRoundRect(
        if (dark) accent else Color.White,
        Offset(width * 0.11f, 10.dp.toPx()),
        Size(width * 0.31f, 4.dp.toPx()),
        CornerRadius(2.dp.toPx()),
    )

    for (top in listOf(22.dp.toPx(), 45.dp.toPx())) {
        drawRoundRect(
            if (dark) Color(0xFF2D343B) else Color.White,
            Offset(width * 0.09f, top),
            Size(width * 0.82f, 18.dp.toPx()),
            CornerRadius(5.dp.toPx()),
        )
        drawCircle(accent, 4.dp.toPx(), Offset(width * 0.2f, top + 9.dp.toPx()))
        drawRoundRect(
            if (dark) Color(0xFF5C6975) else Color(0xFFC6D0E4),
            Offset(width * 0.31f, top + 7.5.dp.toPx()),
            Size(width * 0.5f, 3.dp.toPx()),
            CornerRadius(2.dp.toPx()),
        )
    }
}
