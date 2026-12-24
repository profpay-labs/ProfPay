package com.profpay.feature.onboarding.presentation.recovery.input

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.presentation.ui.components.custom.ErrorSignal
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.sectionTitle
import com.profpay.core.ui.R as UiR

@Composable
internal fun RecoveryWordInput(
    phrase: RecoveryPhrase,
    enabled: Boolean,
    onPaste: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val index = phrase.active
    val colors = MaterialTheme.colorScheme
    val invalid = phrase.isInvalid(index)
    val focus = remember { FocusRequester() }

    LaunchedEffect(index, phrase.keyboardOpen, enabled) {
        if (enabled && phrase.keyboardOpen) focus.requestFocus()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        RecoveryWordNavigation(phrase, enabled)

        val shape = RoundedCornerShape(17.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).background(colors.surface, shape)
                .border(1.6.dp, if (invalid) colors.error else colors.primary, shape)
                .padding(start = 14.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Поле не создаёт соединение с системной клавиатурой и не отдаёт слово службам автозаполнения.
            Row(
                Modifier.weight(1f).heightIn(min = 52.dp).focusRequester(focus)
                    .focusProperties { canFocus = enabled }
                    .onPreviewKeyEvent { handleRecoveryKey(it, phrase, enabled, onPaste) }
                    .clickable(interactionSource = null, indication = null, enabled = enabled) {
                        phrase.keyboardOpen = true
                        focus.requestFocus()
                    }
                    .clearAndSetSemantics { contentDescription = "Ввести слово № ${index + 1}" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val empty = phrase.current.isEmpty()
                BasicText(
                    text = when {
                        empty -> "Введите слово"
                        phrase.masked -> "•".repeat(phrase.current.length)
                        else -> phrase.current
                    },
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = if (empty) colors.onSurfaceVariant else colors.onSurface,
                    ),
                    autoSize = TextAutoSize.StepBased(11.sp, if (empty) 16.sp else 21.sp),
                    maxLines = 1,
                )
                if (!empty && phrase.keyboardOpen && enabled) {
                    Spacer(Modifier.size(1.5.dp, 23.dp).background(colors.primary))
                }
            }

            if (phrase.current.isNotEmpty()) {
                IconButton(onClick = phrase::erase, enabled = enabled, modifier = Modifier.size(42.dp)) {
                    Icon(painterResource(UiR.drawable.pp_ui_close), "Очистить слово", Modifier.size(19.dp), colors.onSurfaceVariant)
                }
            } else {
                IconButton(onClick = onPaste, enabled = enabled, modifier = Modifier.size(42.dp)) {
                    Icon(painterResource(UiR.drawable.pp_ui_paste), "Вставить из буфера", Modifier.size(19.dp), colors.primary)
                }
            }

            IconButton(onClick = { phrase.masked = !phrase.masked }, enabled = enabled, modifier = Modifier.size(42.dp)) {
                Icon(
                    painterResource(if (phrase.masked) UiR.drawable.pp_ui_eye else UiR.drawable.pp_ui_hide),
                    if (phrase.masked) "Показать слова" else "Скрыть слова",
                    Modifier.size(21.dp),
                    colors.onSurfaceVariant,
                )
            }
        }

        WordSuggestions(phrase, enabled, onPaste)
    }
}

@Composable
private fun RecoveryWordNavigation(phrase: RecoveryPhrase, enabled: Boolean) {
    val index = phrase.active
    val colors = MaterialTheme.colorScheme

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        WordArrow(back = true, enabled = enabled && index > 0) { phrase.select(index - 1) }

        AnimatedContent(
            targetState = index,
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(220)) { it * direction / 3 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(170)) { -it * direction / 3 } + fadeOut(tween(130)))
            },
            label = "RecoveryWordNumber",
        ) { position ->
            Text(
                text = "Слово № ${position + 1}",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.sectionTitle,
                textAlign = TextAlign.Center,
                color = colors.onBackground,
            )
        }

        WordArrow(back = false, enabled = enabled && index < phrase.size - 1) { phrase.select(index + 1) }
    }
}

private fun handleRecoveryKey(
    event: KeyEvent,
    phrase: RecoveryPhrase,
    enabled: Boolean,
    onPaste: () -> Unit,
): Boolean {
    if (!enabled || event.type != KeyEventType.KeyDown) return false

    val letter = event.utf16CodePoint.toChar().lowercaseChar()
    when {
        event.isCtrlPressed && event.key == Key.V -> onPaste()
        event.isCtrlPressed -> return false
        event.key == Key.Backspace -> phrase.deleteLetter()
        event.key == Key.Spacebar || event.key == Key.Enter -> phrase.advance()
        letter in 'a'..'z' -> phrase.append(letter)
        else -> return false
    }

    return true
}

@Composable
private fun WordArrow(back: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(46.dp, 42.dp).background(colors.surface, RoundedCornerShape(13.dp)),
    ) {
        Icon(
            painterResource(UiR.drawable.pp_ui_right),
            if (back) "Предыдущая сота" else "Следующая сота",
            Modifier.size(20.dp).rotate(if (back) 180f else 0f),
            if (enabled) colors.primary else colors.outline,
        )
    }
}

@Composable
private fun WordSuggestions(phrase: RecoveryPhrase, enabled: Boolean, onPaste: () -> Unit) {
    val index = phrase.active
    val colors = MaterialTheme.colorScheme
    val matches = phrase.suggestions
    val columns = if (matches.any { it.length > 6 }) 4 else 5
    val pageSize = 2 * columns
    var page by remember(index, phrase.current, phrase.masked) { mutableIntStateOf(0) }

    var dismissed by remember(index, phrase.current) { mutableStateOf(false) }
    val invalid = phrase.isInvalid(index)
    val minHeight = if (phrase.keyboardOpen) 126.dp else 0.dp
    Column(Modifier.fillMaxWidth().heightIn(min = minHeight), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val warning = remember { MutableTransitionState(false) }
        warning.targetState = invalid && !dismissed && !phrase.masked
        AnimatedVisibility(
            visibleState = warning,
            enter = fadeIn(tween(190)) + slideInVertically(tween(220)) { it / 4 },
            exit = fadeOut(tween(130)),
        ) {
            ErrorSignal(
                title = "Проверьте слово № ${index + 1}",
                message = "Такого слова нет в словаре BIP-39",
                icon = UiR.drawable.pp_ui_edit,
                onDismiss = { dismissed = true },
                action = SignalAction("Исправить слово", {
                    dismissed = true
                    phrase.keyboardOpen = true
                }),
            )
        }
        if (warning.targetState || !warning.isIdle) return@Column

        if (matches.isEmpty()) {
            EmptyWordSuggestions(phrase, invalid, enabled, onPaste)
            return@Column
        }

        Row(Modifier.heightIn(min = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Подсказки", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text(
                matches.size.toString(),
                Modifier.background(colors.primaryContainer, CircleShape).padding(horizontal = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.primary,
            )
            Spacer(Modifier.weight(1f))
            if (matches.size == 1) {
                Text("Одно совпадение", style = MaterialTheme.typography.labelSmall, color = colors.primary)
            } else if (matches.size > pageSize) {
                val pages = (matches.size + pageSize - 1) / pageSize
                Text("${page + 1} / $pages", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Row(
                    Modifier.clickable(enabled, role = Role.Button) { page = (page + 1) % pages }
                        .padding(start = 12.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Ещё", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(16.dp), colors.primary)
                }
            }
        }

        matches.drop(page * pageSize).take(pageSize).chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { word ->
                    val single = matches.size == 1
                    val shape = RoundedCornerShape(if (single) 16.dp else 12.dp)
                    Row(
                        Modifier.weight(1f).heightIn(min = if (single) 52.dp else 42.dp)
                            .shadow(2.dp, shape).clip(shape)
                            .background(if (single) colors.primaryContainer else colors.surface)
                            .clickable(enabled, role = Role.Button) { phrase.choose(index, word) }
                            .padding(horizontal = if (single) 16.dp else 3.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.Bold)) {
                                    append(phrase.current)
                                }
                                append(word.drop(phrase.current.length))
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                            autoSize = TextAutoSize.StepBased(10.sp, if (single) 19.sp else 15.sp),
                            maxLines = 1,
                        )
                        if (single) {
                            Spacer(Modifier.weight(1f))
                            Icon(painterResource(UiR.drawable.pp_ui_forward), null, Modifier.size(21.dp).rotate(-45f), colors.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.EmptyWordSuggestions(
    phrase: RecoveryPhrase,
    invalid: Boolean,
    enabled: Boolean,
    onPaste: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Text(
        text = when {
            invalid -> "Такого слова нет в словаре BIP-39"
            phrase.masked -> "Слова и подсказки скрыты"
            else -> "Введите две буквы для подсказок"
        },
        modifier = Modifier.padding(vertical = 6.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = if (invalid) colors.error else colors.onSurfaceVariant,
    )
    if (phrase.keyboardOpen && phrase.current.isEmpty()) {
        Row(
            Modifier.align(Alignment.CenterHorizontally)
                .clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onPaste)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(UiR.drawable.pp_ui_paste), null, Modifier.size(18.dp), colors.primary)
            Text("Вставить всю фразу", color = colors.primary, style = MaterialTheme.typography.compactAction)
        }
    }
}
