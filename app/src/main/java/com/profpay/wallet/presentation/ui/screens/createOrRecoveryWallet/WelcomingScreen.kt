package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.AgreementSections
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.agreementSections
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotBackground
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.welcoming.WelcomingViewModel
import kotlinx.coroutines.launch

@Composable
fun WelcomingScreen(
    viewModel: WelcomingViewModel = hiltViewModel(),
    goToCreateOrRecovery: () -> Unit,
) {
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    WelcomeContent(saving = saving) {
        if (saving) return@WelcomeContent
        saving = true

        scope.launch {
            if (viewModel.acceptAgreement()) {
                goToCreateOrRecovery()
            } else {
                saving = false
                failed = true
            }
        }
    }
    if (failed) {
        PrismError(
            title = "Согласие не сохранено",
            message = "Вернитесь к соглашению и попробуйте ещё раз.",
            actionLabel = "К соглашению",
            actionIcon = R.drawable.pp_forward,
            onAction = { failed = false },
            onDismiss = { failed = false },
        )
    }
}

@Composable
internal fun WelcomeContent(saving: Boolean, onContinue: () -> Unit) {
    var reading by rememberSaveable { mutableStateOf(false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableIntStateOf(-1) }
    val sections = rememberLazyListState()
    val welcome = rememberScrollState()

    BackHandler(enabled = reading) { reading = false }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            targetState = reading,
            modifier = Modifier.fillMaxWidth().weight(1f),
            transitionSpec = {
                val direction = if (targetState) SlideDirection.Left else SlideDirection.Right
                slideIntoContainer(direction, tween(320)) togetherWith slideOutOfContainer(direction, tween(320))
            },
            label = "WelcomeAgreement",
        ) { showAgreement ->
            if (showAgreement) {
                AgreementSections(
                    listState = sections,
                    expanded = expanded,
                    onExpand = { expanded = if (expanded == it) -1 else it },
                    onBack = { reading = false },
                )
            } else {
                WelcomeIntro(welcome, onRead = { reading = true })
            }
        }

        AgreementActions(
            checked = checked,
            saving = saving,
            onCheck = { checked = it },
            onContinue = onContinue,
        )
    }
}

@Composable
private fun WelcomeIntro(scroll: ScrollState, onRead: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val compact = maxHeight < 490.dp
        val largeText = LocalDensity.current.fontScale > 1.3f
        val heroHeight = if (compact) {
            maxHeight * 0.32f
        } else {
            minOf(maxWidth * 0.94f, maxHeight * 0.53f, maxHeight - 286.dp, 410.dp)
        }

        val artHeight = (heroHeight - statusBar).coerceAtLeast(0.dp)
        val artInset = maxWidth * 0.06f
        val sheetHeight = maxHeight - heroHeight
        val titleGap = if (compact) 16.dp else (sheetHeight * 0.125f).coerceIn(24.dp, 52.dp)
        val linkGap = if (compact) 16.dp else (sheetHeight * 0.115f).coerceIn(20.dp, 44.dp)

        Box(Modifier.fillMaxWidth().height(heroHeight + 32.dp).prismBackdrop(dark))

        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth()) {
                Image(
                    painterResource(if (dark) R.drawable.welcome_prism_mint else R.drawable.welcome_prism_blue),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(artHeight)
                        .padding(horizontal = artInset, vertical = 5.dp),
                )
                ConnectionCapsule(Modifier.align(Alignment.TopEnd).padding(end = 16.dp), compact = true)
            }

            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = sheetHeight),
                color = colors.background,
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            ) {
                Column(
                    Modifier.padding(start = 20.dp, end = 20.dp, top = titleGap, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BasicText(
                        text = buildAnnotatedString {
                            append("Добро пожаловать\nв ")
                            withStyle(SpanStyle(color = colors.primary)) { append("ProfPay") }
                        },
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight(650),
                            letterSpacing = (-0.034).em,
                            lineHeight = 1.12.em,
                            textAlign = TextAlign.Center,
                            color = colors.onBackground,
                        ),
                        autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 34.sp),
                        maxLines = 2,
                    )

                    if (!compact || !largeText) {
                        Text(
                            text = if (compact) {
                                "Прочитайте условия перед настройкой кошелька."
                            } else {
                                "Прочитайте и примите условия, чтобы перейти к настройке кошелька."
                            },
                            modifier = Modifier.widthIn(max = 332.dp).padding(top = 13.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center,
                            color = colors.onSurfaceVariant,
                        )
                    }

                    AgreementLink(onRead, Modifier.padding(top = linkGap))
                }
            }
        }
    }
}

@Composable
private fun AgreementLink(onRead: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.widthIn(max = 480.dp).fillMaxWidth(),
        onClick = onRead,
        color = colors.surface,
        shape = RoundedCornerShape(21.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (LocalDensity.current.fontScale <= 1.3f) {
                Box(
                    Modifier.size(49.dp, 44.dp).sotBackground(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.pp_settings_file), null, Modifier.size(24.dp), tint = colors.primary)
                }
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                BasicText(
                    "Пользовательское соглашение",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = colors.onSurface,
                        letterSpacing = (-0.35).sp,
                    ),
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 15.sp),
                    maxLines = 2,
                )
                Text(
                    "${agreementSections.size} разделов",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }

            Icon(painterResource(R.drawable.pp_right), null, Modifier.size(19.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun AgreementActions(
    checked: Boolean,
    saving: Boolean,
    onCheck: (Boolean) -> Unit,
    onContinue: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val active = checked && !saving
    val disabled = if (colors.isGraphite) colors.surfaceContainerHigh else colors.outlineVariant
    val start = if (colors.isGraphite) Color(0xFF90F5D2) else Color(0xFF376FFF)
    val end = if (colors.isGraphite) Color(0xFF67DBB6) else Color(0xFF194BD8)

    val left by animateColorAsState(if (active) start else disabled, label = "AcceptStart")
    val right by animateColorAsState(if (active) end else disabled, label = "AcceptEnd")

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .toggleable(checked, enabled = !saving, role = Role.Checkbox, onValueChange = onCheck)
                .heightIn(min = 48.dp)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            Checkbox(
                checked = checked,
                enabled = !saving,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(uncheckedColor = colors.outline),
            )

            Text(
                text = "Я принимаю условия соглашения",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = colors.onBackground,
            )
        }

        val shape = RoundedCornerShape(18.dp)
        Button(
            enabled = active,
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .background(Brush.horizontalGradient(listOf(left, right)), shape),
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = colors.onSurfaceVariant,
            ),
        ) {
            Text("Продолжить", style = MaterialTheme.typography.bodyLarge, fontSize = 17.sp)
            Icon(painterResource(R.drawable.pp_forward), null, Modifier.padding(start = 10.dp).size(20.dp))
        }
    }
}
