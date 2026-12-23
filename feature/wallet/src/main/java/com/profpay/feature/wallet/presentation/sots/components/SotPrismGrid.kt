package com.profpay.feature.wallet.presentation.sots.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.profpay.core.ui.components.sot.sotDigit
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.sot.prismContours
import com.profpay.feature.wallet.presentation.components.sot.prismGlass
import com.profpay.feature.wallet.presentation.components.sot.sotTitle
import com.profpay.feature.wallet.presentation.sots.SotBalance
import com.profpay.wallet.presentation.ui.theme.isGraphite

private val positions = listOf(
    Offset.Zero,
    Offset(0f, -2f),
    Offset(1f, -1f),
    Offset(1f, 1f),
    Offset(0f, 2f),
    Offset(-1f, 1f),
    Offset(-1f, -1f),
)

private val tileShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height

    moveTo(0f, h / 2)
    lineTo(w / 4, 0f)
    lineTo(w * 0.75f, 0f)
    lineTo(w, h / 2)
    lineTo(w * 0.75f, h)
    lineTo(w / 4, h)
    close()
}

private val liftSpec = tween<Float>(280, easing = CubicBezierEasing(0.22f, 0.8f, 0.25f, 1f))

@Composable
internal fun SotPrismGrid(
    cells: List<SotBalance>,
    selectedIndex: Int,
    onCellClick: (SotBalance) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val activeInk = if (dark) Color(0xFF084E44) else Color(0xFF113DAF)
    val shadow = if (dark) Color(0xFF021714) else Color(0xFF03217D)

    BoxWithConstraints(
        modifier = modifier.aspectRatio(360f / 265f).prismContours(dark).selectableGroup(),
        contentAlignment = Alignment.Center,
    ) {
        val stepX = this.maxWidth * (105.65f / 360f)
        val stepY = this.maxHeight * (61f / 374f)
        val tileWidth = this.maxWidth * 0.375f
        val tileHeight = this.maxHeight * 0.31f

        positions.forEachIndexed { index, point ->
            val cell = cells.firstOrNull { it.index == index }
            val selected = cell != null && selectedIndex == index
            val slotTitle = stringResource(R.string.wallet_sot_number, (index + 1).toString())
            val description = if (cell == null) {
                stringResource(R.string.wallet_sots_slot_unavailable, slotTitle)
            } else {
                stringResource(R.string.wallet_sots_slot_balance, cell.address.sotTitle(), cell.amount)
            }
            val progress by animateFloatAsState(if (selected) 1f else 0f, liftSpec, label = slotTitle)

            Box(
                Modifier
                    // Выбранная сота сразу перекрывает весь ряд, включая центральную.
                    .zIndex(if (selected) 3f else point.y)
                    .offset(stepX * point.x, stepY * point.y)
                    .size(tileWidth, tileHeight)
                    .graphicsLayer {
                        translationY = -size.height * 0.145f * progress
                        alpha = if (cell == null) 0.34f else 1f
                        clip = false
                    }.shadow(12.dp, tileShape, clip = false, ambientColor = shadow, spotColor = shadow)
                    .prismGlass(dark) { progress }
                    .clip(tileShape)
                    .selectable(
                        selected = selected,
                        enabled = cell != null,
                        role = Role.Button,
                        onClick = { if (cell != null) onCellClick(cell) },
                    ).semantics {
                        contentDescription = description
                    }.sotDigit(index + 1, 0.31f) { lerp(Color.White, activeInk, progress) },
            )
        }
    }
}
