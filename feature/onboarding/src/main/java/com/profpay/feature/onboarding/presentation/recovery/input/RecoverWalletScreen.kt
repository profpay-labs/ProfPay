package com.profpay.feature.onboarding.presentation.recovery.input

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.feature.onboarding.presentation.seed.SeedActionButton
import com.profpay.feature.onboarding.presentation.seed.SeedStatusBar
import com.profpay.feature.onboarding.presentation.seed.SeedTopBar
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
fun RecoverWalletScreen(
    phrase: RecoveryPhrase,
    checking: Boolean,
    onPaste: () -> Unit,
    onBack: () -> Unit,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    verificationAddress: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val keyboard = if (colors.isGraphite) Color(0xFF1D242B) else Color(0xFFE1E6F0)
    val open = phrase.keyboardOpen
    BackHandler(enabled = open) { phrase.keyboardOpen = false }

    Column(
        modifier.fillMaxSize().background(if (open) keyboard else colors.background).walletNavigationPadding()
            .background(colors.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewport = this.maxHeight
            val scroll = rememberScrollState()
            val compact = open && viewport < 530.dp
            val cellWidth = when {
                !open -> 72.dp
                compact -> 42.dp
                else -> ((viewport - 410.dp) / 3).coerceIn(46.dp, 62.dp)
            }
            val spacing = ((viewport - 580.dp) / 5).coerceIn(0.dp, 24.dp)

            // На низких экранах поле и варианты остаются рядом с клавиатурой.
            LaunchedEffect(scroll.maxValue, open, phrase.active) {
                scroll.scrollTo(if (open) scroll.maxValue else 0)
            }

            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = viewport),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.fillMaxWidth().clipToBounds().prismBackdrop(colors.isGraphite).statusBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SeedTopBar(step = 1, compact = true, onBack = onBack) {
                        if (compact) {
                            PhraseLengthMenu(phrase, enabled = !checking, compact = true)
                        } else {
                            BasicText(
                                text = if (verificationAddress == null) "Восстановление" else "Проверка копии",
                                style = MaterialTheme.typography.titleSmall.copy(color = Color.White),
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(10.sp, 16.sp),
                            )
                        }
                    }

                    if (!compact) {
                        Text(
                            verificationAddress ?: "Введите seed-фразу",
                            modifier = Modifier.padding(top = spacing / 2, bottom = spacing / 4),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            color = Color.White,
                        )
                        PhraseLengthMenu(phrase, enabled = !checking)
                    }

                    RecoveryCells(
                        phrase = phrase,
                        enabled = !checking,
                        maxCellWidth = cellWidth,
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = if (compact) 3.dp else 7.dp + spacing),
                    )

                    Spacer(
                        Modifier.fillMaxWidth().height(16.dp + spacing / 2)
                            .background(colors.background, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)),
                    )
                }

                RecoveryWordInput(
                    phrase = phrase,
                    enabled = !checking,
                    onPaste = onPaste,
                    modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth().padding(horizontal = 18.dp)
                        .padding(top = spacing / 2),
                )

                if (!open) {
                    TextButton(onClick = onPaste, enabled = !checking) {
                        Icon(painterResource(UiR.drawable.pp_ui_paste), null, Modifier.size(18.dp))
                        Text("Вставить всю фразу", Modifier.padding(start = 7.dp))
                    }

                    Spacer(Modifier.weight(1f))
                    Text(
                        verificationAddress ?: "Никому не сообщайте seed-фразу",
                        Modifier.padding(vertical = 10.dp),
                        style = MaterialTheme.typography.detail,
                        color = colors.onSurfaceVariant,
                    )
                    SeedActionButton(
                        label = when {
                            checking -> "Проверяем…"
                            phrase.ready -> "Продолжить"
                            else -> "Следующее слово"
                        },
                        enabled = !checking && phrase.validWord,
                        onClick = {
                            if (phrase.ready) {
                                phrase.submit(onSubmit)
                            } else {
                                phrase.advance()
                                phrase.keyboardOpen = true
                            }
                        },
                        modifier = Modifier.widthIn(max = 500.dp).padding(horizontal = 18.dp).padding(bottom = 14.dp),
                    )
                }
            }

            SeedStatusBar(scroll)
        }

        if (open) {
            Box(
                Modifier.fillMaxWidth().background(keyboard, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                RecoveryKeyboard(phrase, enabled = !checking)
            }
        }
    }
}

@Composable
private fun PhraseLengthMenu(phrase: RecoveryPhrase, enabled: Boolean, compact: Boolean = false) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            Modifier.clickable(enabled) { expanded = true }
                .padding(horizontal = if (compact) 0.dp else 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val unit = if (phrase.size == 21) "слова" else "слов"
            val progress = "${phrase.completed} из ${phrase.size} $unit"
            BasicText(
                text = if (compact) progress else "Введено $progress",
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(10.sp, 14.sp),
            )
            Icon(painterResource(UiR.drawable.pp_ui_down), "Количество слов", Modifier.padding(start = 5.dp).size(16.dp), Color.White)
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RecoveryPhrase.lengths.forEach { length ->
                val label = when (length) {
                    21 -> "21 слово"
                    24 -> "24 слова"
                    else -> "$length слов"
                }
                DropdownMenuItem(
                    text = { Text(label) },
                    enabled = phrase.canResize(length),
                    onClick = {
                        phrase.resize(length)
                        expanded = false
                    },
                )
            }
        }
    }
}
