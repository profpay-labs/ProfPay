package com.profpay.feature.settings.presentation.security.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
fun Modifier.securitySurface(radius: Dp = 22.dp): Modifier {
    val colors = MaterialTheme.colorScheme
    val shadowColor = if (colors.isGraphite) Color.Black else Color(0x48132B60)

    return shadow(5.dp, RoundedCornerShape(radius), clip = true, ambientColor = shadowColor, spotColor = shadowColor)
        .background(colors.surface)
}

@Composable
fun Modifier.securityButton(onClick: () -> Unit, radius: Dp = 22.dp, enabled: Boolean = true): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.977f else 1f, tween(145), label = "Нажатие карточки")

    val scaled = graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }

    return scaled.securitySurface(radius).clickable(
        enabled = enabled,
        interactionSource = interactions,
        indication = LocalIndication.current,
        role = Role.Button,
        onClick = onClick,
    )
}
