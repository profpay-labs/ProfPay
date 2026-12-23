package com.profpay.feature.onboarding.presentation.recovery.input

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun RecoveryKeyboard(phrase: RecoveryPhrase, enabled: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite
    val key = if (dark) Color(0xFF333C45) else Color.White
    val action = if (dark) Color(0xFF424E58) else Color(0xFFCBD7EB)
    val canAdvance = enabled && phrase.validWord

    Column(
        modifier.widthIn(max = 530.dp).fillMaxWidth().padding(horizontal = 3.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        keyRows.forEachIndexed { row, letters ->
            Row(Modifier.fillMaxWidth(if (row == 1) 0.9f else 1f)) {
                if (row == keyRows.lastIndex) {
                    RecoveryKey(Modifier.weight(1.5f), action, enabled && phrase.active > 0, {
                        phrase.select(phrase.active - 1)
                    }) {
                        Icon(
                            painterResource(UiR.drawable.pp_ui_right),
                            "Предыдущее слово",
                            Modifier.rotate(180f).size(20.dp),
                            if (phrase.active > 0) colors.onSurface else colors.onSurfaceVariant,
                        )
                    }
                }

                letters.forEach { letter ->
                    RecoveryKey(Modifier.weight(1f), key, enabled, { phrase.append(letter) }) {
                        Text(
                            text = letter.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 19.sp,
                            color = colors.onSurface,
                        )
                    }
                }

                if (row == keyRows.lastIndex) {
                    RecoveryKey(Modifier.weight(1.5f), action, enabled, phrase::deleteLetter) {
                        Icon(painterResource(UiR.drawable.pp_ui_pin_erase), "Стереть букву", Modifier.size(22.dp), colors.onSurface)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(2.35f),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(UiR.drawable.pp_ui_shield), null, Modifier.size(16.dp), colors.onSurfaceVariant)
                    Icon(Icons.Default.Check, null, Modifier.size(9.dp), colors.onSurfaceVariant)
                }
                BasicText(
                    text = "BIP-39",
                    style = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant),
                    autoSize = TextAutoSize.StepBased(8.sp, 12.sp),
                    maxLines = 1,
                )
            }

            RecoveryKey(Modifier.weight(5.9f), key, canAdvance, phrase::advance) {
                Text(
                    text = when {
                        !phrase.validWord -> "English"
                        phrase.ready -> "Готово"
                        else -> "Далее"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 17.sp,
                    color = if (canAdvance) colors.onSurface else colors.onSurfaceVariant,
                )
            }

            RecoveryKey(
                modifier = Modifier.weight(1.75f),
                color = if (canAdvance) colors.primary else action,
                enabled = canAdvance,
                onClick = phrase::advance,
                shape = CircleShape,
            ) {
                Icon(
                    painterResource(UiR.drawable.pp_ui_forward),
                    contentDescription = "Далее",
                    modifier = Modifier.size(22.dp),
                    tint = if (canAdvance) colors.onPrimary else colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecoveryKey(
    modifier: Modifier,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(8.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier.height(44.dp).padding(2.dp).shadow(1.dp, shape).clip(shape).background(color)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private val keyRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
