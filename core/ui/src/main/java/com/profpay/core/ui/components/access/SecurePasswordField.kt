package com.profpay.core.ui.components.access

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.profpay.core.ui.R
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.core.ui.R as UiR

@Composable
fun SecurePasswordField(
    label: String,
    state: TextFieldState,
    errorMessage: String?,
    maxLength: Int,
    modifier: Modifier = Modifier,
    nextField: FocusRequester? = null,
    @DrawableRes leadingIcon: Int? = null,
    accepted: Boolean = false,
    enabled: Boolean = true,
) {
    val passwordLimit = remember(maxLength) {
        InputTransformation {
            if (length > maxLength) delete(maxLength, length)
        }
    }
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val empty = state.text.isEmpty()
    // Диалог забирает фокус окна без ON_PAUSE. Под ним пароль тоже должен быть скрыт.
    var visible by remember(empty, LocalWindowInfo.current.isWindowFocused) { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { visible = false }

    val shape = RoundedCornerShape(16.dp)
    val invalid = errorMessage != null
    val border by animateColorAsState(
        targetValue = when {
            invalid -> colors.error
            focused -> colors.primary
            leadingIcon != null -> colors.outlineVariant
            else -> Color.Transparent
        },
        animationSpec = tween(160),
        label = "PasswordBorder",
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            invalid -> colors.error
            accepted -> colors.greenColor
            focused -> colors.primary
            else -> colors.onSurfaceVariant
        },
        animationSpec = tween(160),
        label = "Подпись поля пароля",
    )
    val background = if (leadingIcon != null && focused && !invalid) colors.surface else colors.surfaceContainerHigh
    val lift by animateFloatAsState(
        targetValue = if (focused || !empty) 1f else 0f,
        animationSpec = tween(160),
        label = "PasswordLabel",
    )

    BasicSecureTextField(
        state = state,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .background(background, shape)
            .background(colors.error.copy(alpha = if (invalid) .08f else 0f), shape)
            .border(1.5.dp, border, shape)
            .semantics { if (errorMessage != null) error(errorMessage) },
        inputTransformation = passwordLimit,
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 16.sp,
            color = colors.onSurface,
            letterSpacing = if (visible) 0.sp else 2.sp,
        ),
        cursorBrush = SolidColor(colors.primary),
        interactionSource = interactions,
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = if (nextField == null) ImeAction.Done else ImeAction.Next,
        ),
        onKeyboardAction = { defaultAction ->
            if (nextField == null) defaultAction() else nextField.requestFocus()
        },
        decorator = { input ->
            Row(
                modifier = Modifier
                    .heightIn(min = if (leadingIcon == null) 60.dp else 56.dp)
                    .padding(start = if (leadingIcon == null) 15.dp else 13.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingIcon != null) {
                    Icon(
                        painter = painterResource(leadingIcon),
                        contentDescription = null,
                        modifier = Modifier.padding(end = 10.dp).size(19.dp),
                        tint = if (accepted) colors.onSurfaceVariant else labelColor,
                    )
                }

                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        text = label,
                        modifier = Modifier.graphicsLayer { translationY = 10.sp.toPx() * (1f - lift) },
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = (14f - 2f * lift).sp,
                        lineHeight = 17.sp,
                        color = labelColor,
                    )
                    input()
                }

                IconButton(onClick = { visible = !visible }, enabled = enabled && !empty) {
                    Icon(
                        painter = painterResource(if (visible) UiR.drawable.pp_ui_hide else UiR.drawable.pp_ui_eye),
                        contentDescription = if (visible) stringResource(R.string.pp_ui_hide_password) else stringResource(R.string.pp_ui_show_password),
                        modifier = Modifier.size(21.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        },
    )
}
