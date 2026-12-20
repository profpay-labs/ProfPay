package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryCells
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryKeyboard
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryPhrase
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryWordInput
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.SeedActionButton
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.widgets.SeedStatusBar
import com.profpay.wallet.presentation.ui.widgets.SeedTopBar
import com.profpay.wallet.presentation.viewmodel.createorrecovery.RecoverWalletViewModel
import kotlinx.coroutines.launch

@Composable
fun RecoverWalletScreen(
    goToRecoveringWalletAdding: () -> Unit,
    viewModel: RecoverWalletViewModel = hiltViewModel(),
    goToBack: () -> Unit,
) {
    SecureSeedWindow()

    val phrase = remember { RecoveryPhrase() }
    val result by viewModel.submission.collectAsStateWithLifecycle()
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val messages = rememberWalletMessages()
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { phrase.masked = true }

    val connection = LocalConnection.current
    LaunchedEffect(result) {
        when (result) {
            is RecoveryResult.Success -> {
                viewModel.consumeSubmission()
                phrase.clear()
                goToRecoveringWalletAdding()
                return@LaunchedEffect
            }
            RecoveryResult.RepeatingMnemonic -> messages.signal(
                "Кошелёк уже добавлен", "Он доступен в списке кошельков.",
            )
            RecoveryResult.InvalidMnemonic -> messages.signal(
                "Проверьте сид-фразу",
                "Проверьте написание и порядок слов сид-фразы.",
                icon = R.drawable.pp_edit,
                action = SignalAction("К вводу фразы", { phrase.keyboardOpen = true }),
            )
            is RecoveryResult.Error, RecoveryResult.AddressNotFound -> {
                if (connection.issue != null) {
                    connection.showIssue(
                        "Для импорта нового кошелька нужна связь. Введённые слова останутся на этом экране.",
                    )
                } else {
                    messages.critical("Не удалось проверить кошелёк", "Проверьте данные и повторите попытку.")
                }
            }
            else -> return@LaunchedEffect
        }

        viewModel.consumeSubmission()
    }

    Box(Modifier.fillMaxSize()) {
        RecoveryContent(
            phrase = phrase,
            checking = checking,
            onPaste = {
                scope.launch {
                    val text = try {
                        clipboard.getClipEntry()?.clipData?.getItemAt(0)?.text?.toString()
                    } catch (_: SecurityException) {
                        null
                    }

                    if (viewModel.checking.value) return@launch
                    val error = when {
                        text.isNullOrBlank() -> "В буфере обмена нет доступного текста"
                        !phrase.paste(text) -> "Вставьте одно слово или фразу из 12, 15, 18, 21 или 24 английских слов"
                        else -> return@launch
                    }
                    messages.signal("Не удалось вставить", error, transient = true)
                }
            },
            onBack = goToBack,
            onSubmit = viewModel::recoverWallet,
        )
        WalletMessageHost(
            messages,
            Modifier.align(if (phrase.keyboardOpen) Alignment.TopCenter else Alignment.BottomCenter)
                .statusBarsPadding().padding(top = 8.dp, bottom = if (phrase.keyboardOpen) 0.dp else 88.dp),
        )
    }
}

@Composable
internal fun RecoveryContent(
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
            val viewport = maxHeight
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
                        Icon(painterResource(R.drawable.pp_paste), null, Modifier.size(18.dp))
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
            Icon(painterResource(R.drawable.pp_down), "Количество слов", Modifier.padding(start = 5.dp).size(16.dp), Color.White)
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

@Composable
fun BottomButtonsForCoRFeature(
    goToBack: () -> Unit,
    goToNext: () -> Unit,
    allowGoToNext: Boolean,
    currentScreen: Int,
    quantityScreens: Int,
) {
    val colors = MaterialTheme.colorScheme
    val colorGoToNext = if (allowGoToNext) colors.onPrimary else colors.outline

    Row(modifier = Modifier.fillMaxWidth(0.9f), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(0.33f), contentAlignment = Alignment.CenterStart) {
            IconButton(
                onClick = { goToBack() },
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .size(width = 72.dp, height = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = colors.primary,
                )
            }
        }
        Row(
            modifier = Modifier.weight(0.33f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            for (i in 1..quantityScreens) {
                val color =
                    if (i == currentScreen) {
                        colors.primary
                    } else {
                        colors.outlineVariant
                    }
                Box(
                    modifier =
                        Modifier
                            .padding(horizontal = 4.dp)
                            .clip(CircleShape)
                            .background(color)
                            .size(10.dp),
                )
            }
        }
        Box(modifier = Modifier.weight(0.33f), contentAlignment = Alignment.CenterEnd) {
            IconButton(
                onClick = goToNext,
                enabled = allowGoToNext,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (allowGoToNext) colors.primary else colors.surface)
                        .size(width = 72.dp, height = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Далее",
                    tint = colorGoToNext,
                )
            }
        }
    }
}
