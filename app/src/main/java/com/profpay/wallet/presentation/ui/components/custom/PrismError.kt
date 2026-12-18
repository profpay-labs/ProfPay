package com.profpay.wallet.presentation.ui.components.custom

import android.os.Build
import android.view.WindowManager
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun PrismError(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: (() -> Unit)?,
    @DrawableRes icon: Int = R.drawable.pp_error_mark,
    @DrawableRes actionIcon: Int? = null,
) {
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    var closing by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }

    fun close(confirm: Boolean) {
        if (closing) return
        confirmed = confirm
        closing = true
        visible.targetState = false
    }

    // Не передаём повторные нажатия и системный Back во время закрытия.
    if (closing && visible.isIdle) {
        LaunchedEffect(Unit) {
            if (confirmed) onAction() else onDismiss?.invoke()
        }
        return
    }

    Dialog(
        onDismissRequest = { if (onDismiss != null) close(false) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = onDismiss != null,
            dismissOnClickOutside = onDismiss != null,
        ),
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            val radius = with(LocalDensity.current) { 12.dp.roundToPx() }
            LaunchedEffect(window, radius) {
                if (window != null) {
                    window.attributes = window.attributes.apply {
                        flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                        blurBehindRadius = radius
                    }
                }
            }
        }

        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(190)) + scaleIn(tween(260), initialScale = .92f) +
                slideInVertically(tween(260)) { it / 32 },
            exit = fadeOut(tween(145)) + scaleOut(tween(145), targetScale = .96f),
        ) {
            val colors = MaterialTheme.colorScheme
            val styles = MaterialTheme.typography
            val blush = if (colors.isGraphite) Color(0xFF3D282E) else Color(0xFFFFF0F2)

            Surface(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(.90f).semantics { paneTitle = title },
                shape = RoundedCornerShape(30.dp),
                color = colors.surface,
            ) {
                Box(
                    Modifier.drawWithCache {
                        val glow = Brush.radialGradient(
                            listOf(blush, Color.Transparent),
                            center = Offset(size.width / 2, size.height * .11f),
                            radius = size.width * .59f,
                        )
                        onDrawBehind { drawRect(glow) }
                    },
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(start = 21.dp, end = 21.dp, top = 23.dp, bottom = 21.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ErrorCrystal(icon)
                        Text(
                            text = title,
                            modifier = Modifier.padding(top = 14.dp).semantics { heading() },
                            style = styles.headlineSmall.copy(fontSize = 23.sp, lineHeight = 27.sp, lineBreak = LineBreak.Heading),
                            textAlign = TextAlign.Center,
                            color = colors.onSurface,
                        )
                        Text(
                            text = message,
                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 23.dp),
                            style = styles.bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp, lineBreak = LineBreak.Heading),
                            textAlign = TextAlign.Center,
                            color = colors.onSurfaceVariant,
                        )

                        val shape = RoundedCornerShape(18.dp)
                        Button(
                            onClick = { close(true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 55.dp)
                                .background(swipeGradient(), shape),
                            shape = shape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        ) {
                            Text(actionLabel, Modifier.weight(1f, fill = false), style = styles.bodyLarge, textAlign = TextAlign.Center)
                            if (actionIcon != null) {
                                Icon(painterResource(actionIcon), null, Modifier.padding(start = 8.dp).size(21.dp))
                            }
                        }
                    }

                    if (onDismiss != null) {
                        IconButton(
                            onClick = { close(false) },
                            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                        ) {
                            Icon(painterResource(R.drawable.pp_close), "Закрыть", Modifier.size(20.dp), colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
