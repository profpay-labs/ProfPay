package com.profpay.feature.onboarding.presentation.seed

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.feature.onboarding.R
import com.profpay.wallet.presentation.ui.theme.paragraph
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import com.profpay.core.ui.R as UiR

@Composable
fun SeedConfirmationScreen(
    words: List<String>,
    goToBack: () -> Unit,
    goToWalletAdded: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Не сохраняем слова и ответы в Bundle. При смене кошелька старые кнопки исчезают сразу.
    key(words) {
        val confirmation = remember { SeedConfirmation(words) }
        val colors = MaterialTheme.colorScheme

        SeedStepLayout(
            step = 2,
            onBack = goToBack,
            modifier = modifier,
            header = { compact ->
                Text(
                    text = "Проверка фразы",
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 16.dp)
                        .semantics { heading() },
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                    color = Color.White,
                )

                SeedConfirmationCells(
                    questions = confirmation.questions,
                    active = confirmation.active,
                    onSelect = confirmation::select,
                    modifier = Modifier.widthIn(max = if (compact) 328.dp else 420.dp).fillMaxWidth(),
                )
            },
        ) { compact, _ ->
            Column(
                modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 22.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Выберите слово №\u00A0${confirmation.questions[confirmation.active].position}",
                        modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = if (compact) 18.sp else 20.sp,
                        color = colors.onBackground,
                    )
                    Text(
                        text = "${confirmation.answeredCount} из ${confirmation.questions.size}",
                        modifier = Modifier
                            .background(colors.primaryContainer, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                    )
                }

                AnimatedContent(
                    targetState = confirmation.active,
                    transitionSpec = {
                        (fadeIn(tween(160, delayMillis = 65)) + slideInVertically(tween(225)) { it / 6 })
                            .togetherWith(fadeOut(tween(90)))
                    },
                    label = "SeedChoices",
                ) { index ->
                    WordChoices(confirmation.questions[index]) { word -> confirmation.choose(index, word) }
                }

                Row(
                    Modifier.padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val mismatch = confirmation.mismatch
                    Icon(
                        painterResource(if (mismatch) R.drawable.icon_exclamation_mark_in_circle else UiR.drawable.pp_ui_tap_cell),
                        contentDescription = null,
                        modifier = Modifier.size(25.dp),
                        tint = if (mismatch) colors.error else colors.primary,
                    )

                    Text(
                        text = if (mismatch) {
                            "Фраза не совпала. Нажмите на соту, чтобы изменить ответ."
                        } else {
                            "Чтобы изменить ответ, нажмите на соту с нужным номером."
                        },
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.paragraph,
                        color = if (mismatch) colors.error else colors.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            SeedActionButton(
                label = "Проверить",
                enabled = confirmation.canCheck,
                onClick = { if (confirmation.confirm()) goToWalletAdded() },
                modifier = Modifier.widthIn(max = 500.dp).padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun WordChoices(question: SeedConfirmation.Question, onChoose: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val choices = question.choices
        if (this.maxWidth < 88.dp * choices.size * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { word ->
                    WordChoice(word, word == question.answer, { onChoose(word) }, Modifier.fillMaxWidth())
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                choices.forEach { word ->
                    WordChoice(word, word == question.answer, { onChoose(word) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WordChoice(word: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.primary else colors.surface)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 62.dp)
            .padding(horizontal = 5.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = word,
            style = MaterialTheme.typography.bodyLarge.copy(
                color = if (selected) colors.onPrimary else colors.onSurface,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 17.sp),
        )
        if (selected) {
            Icon(
                painterResource(UiR.drawable.pp_ui_check),
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopEnd).size(12.dp),
                tint = colors.onPrimary,
            )
        }
    }
}

@Composable
fun SeedConfirmationPending() {
    Box(
        Modifier.fillMaxSize().walletBackdrop(520.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}
