package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SwipeStyle
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import com.profpay.wallet.presentation.ui.components.custom.swipeGradient
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.splash.SplashPrism
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletRefreshIndicator
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.createorrecovery.CreateNewWalletState
import com.profpay.wallet.presentation.viewmodel.createorrecovery.CreateNewWalletViewModel
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletAddedViewModel
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState
import kotlinx.coroutines.delay

@Composable
fun CreatedWalletAddingScreen(
    goToHome: () -> Unit,
    viewModel: CreateNewWalletViewModel,
    onExpired: () -> Unit,
    added: WalletAddedViewModel = hiltViewModel(),
) {
    val wallet by viewModel.state.collectAsStateWithLifecycle()
    val connection = LocalConnection.current
    val creation by added.creation.collectAsStateWithLifecycle()

    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val openHome by rememberUpdatedState(goToHome)
    val saved = creation as? WalletCreationState.Saved

    BackHandler(enabled = creation == WalletCreationState.Saving || saved != null) {
        // Не прерываем запись и не возвращаемся к подтверждению уже созданного кошелька.
    }

    LaunchedEffect(saved, lifecycle) {
        if (saved != null) {
            delay(if (saved.needsSelection) 2600L else 900L)
            lifecycle.withResumed { openHome() }
        }
    }

    when (val current = wallet) {
        CreateNewWalletState.Loading,
        CreateNewWalletState.Expired,
        CreateNewWalletState.Failed -> Box(
            Modifier.fillMaxSize().prismBackdrop(MaterialTheme.colorScheme.isGraphite),
            contentAlignment = Alignment.Center,
        ) {
            LaunchedEffect(Unit) { onExpired() }
            WalletRefreshIndicator(refreshing = true, progress = 0f, modifier = Modifier.size(52.dp))
        }

        is CreateNewWalletState.Success -> WalletCreationContent(
            state = creation,
            onCreate = { connection.whenOnline { added.onWalletCreatedClicked(current.walletData) } },
        )
    }
}

@Composable
internal fun WalletCreationContent(
    state: WalletCreationState,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val scroll = rememberScrollState()

    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
        val available = maxHeight - getBottomPadding().dp
        val density = LocalDensity.current
        val compact = available < 680.dp || maxWidth < 360.dp || density.fontScale > 1.2f

        val textHeight = (if (compact) 190.dp else 150.dp) * density.fontScale
        val headerHeight = minOf(available * 0.525f, available - 148.dp - textHeight).coerceIn(156.dp, 510.dp)
        val horizontal = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)

        Column(
            modifier = Modifier.fillMaxSize().walletNavigationPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // На очень низком экране сначала видны результат и действие, иллюстрацию можно прокрутить.
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll, reverseScrolling = true),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CreationHeader(
                    state = state,
                    height = headerHeight,
                    modifier = Modifier.fillMaxWidth().clipToBounds().prismBackdrop(colors.isGraphite),
                )

                VerifiedBadge()
                AnimatedContent(
                    targetState = state,
                    transitionSpec = { fadeIn(tween(190, 65)) togetherWith fadeOut(tween(95)) },
                    modifier = Modifier.windowInsetsPadding(horizontal).padding(horizontal = 24.dp),
                    label = "CreationDetails",
                ) { phase ->
                    CreationDetails(phase, compact)
                }
            }

            CreationAction(
                state = state,
                onCreate = onCreate,
                modifier = Modifier
                    .windowInsetsPadding(horizontal)
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun CreationHeader(state: WalletCreationState, height: Dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val elapsed = remember { Animatable(0f) }
    val scale = animateFloatAsState(
        targetValue = if (state is WalletCreationState.Saved) 1.03f else 1f,
        animationSpec = tween(340),
        label = "CreationSeal",
    )

    LaunchedEffect(elapsed) {
        elapsed.animateTo(1000f, tween(800, easing = LinearEasing))
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(R.drawable.pp_vault), null, Modifier.size(31.dp), Color.White)
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    letterSpacing = (-0.045).em,
                )
                ConnectionCapsule(compact = true)
            }

            SplashPrism(
                dark = colors.isGraphite,
                elapsed = { elapsed.value },
                loading = state == WalletCreationState.Saving,
                modifier = Modifier
                    .widthIn(max = minOf(height * 0.92f, (height - 82.dp) * 1.38f))
                    .fillMaxWidth(0.83f)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
            )
        }

        Spacer(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(colors.background, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)),
        )
    }
}

@Composable
private fun VerifiedBadge() {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .background(colors.greenColor.copy(alpha = 0.11f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.pp_settings_verified), null, Modifier.size(18.dp), colors.greenColor)
        Text("Seed-фраза проверена", style = MaterialTheme.typography.bodySmall, color = colors.greenColor)
    }
}

@Composable
private fun CreationDetails(state: WalletCreationState, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val (title, description) = when (state) {
        WalletCreationState.Ready, WalletCreationState.Cancelled, is WalletCreationState.MergeRequired ->
            "Последний шаг" to "Сдвиньте ползунок вправо, чтобы сохранить кошелёк на этом устройстве."
        WalletCreationState.Saving ->
            "Создаём кошелёк" to "Дождитесь завершения. Оставьте приложение открытым."
        is WalletCreationState.Saved -> "Кошелёк создан" to if (state.needsSelection) {
            "Выберите его в списке кошельков."
        } else {
            "Всё готово. Переходим на главный экран."
        }
        is WalletCreationState.Failed -> state.title to state.message
    }

    Column(
        modifier = Modifier
            .padding(top = if (compact) 12.dp else 18.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.displayMedium,
            fontSize = if (compact) 26.sp else 31.sp,
            letterSpacing = (-0.045).em,
            textAlign = TextAlign.Center,
            color = colors.onBackground,
        )

        if (state is WalletCreationState.Failed) {
            Row(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .background(colors.error.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(painterResource(R.drawable.icon_exclamation_mark_in_circle), null, Modifier.size(20.dp), colors.error)
                Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.error, lineHeight = 1.4.em)
            }
        } else {
            Text(
                text = description,
                modifier = Modifier.widthIn(max = 318.dp),
                style = MaterialTheme.typography.titleSmall.copy(lineBreak = LineBreak.Heading),
                color = colors.onSurfaceVariant,
                lineHeight = 1.44.em,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CreationAction(
    state: WalletCreationState,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    AnimatedContent(
        targetState = state,
        modifier = modifier,
        contentAlignment = Alignment.Center,
        transitionSpec = { fadeIn(tween(180, 90)) togetherWith fadeOut(tween(135)) },
        label = "CreationAction",
    ) { phase ->
        if (phase == WalletCreationState.Ready || phase is WalletCreationState.Failed) {
            SwipeToConfirm(
                enabled = true,
                label = if (phase is WalletCreationState.Failed) "Сдвиньте ещё раз" else "Создать кошелёк",
                actionDescription = "Создать кошелёк",
                onConfirm = onCreate,
                onAccessibleConfirm = onCreate,
                style = SwipeStyle.Primary,
            )
        } else {
            val saving = phase == WalletCreationState.Saving
            val background = if (saving) {
                Modifier.background(swipeGradient(), CircleShape)
            } else {
                Modifier.background(colors.greenColor.copy(alpha = 0.11f), CircleShape)
            }

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).then(background),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (saving) {
                    WalletRefreshIndicator(
                        refreshing = true,
                        progress = 0f,
                        modifier = Modifier
                            .size(30.dp)
                            .background(if (colors.isGraphite) colors.onPrimary else Color.Transparent, CircleShape)
                            .padding(2.dp),
                    )
                } else {
                    Icon(painterResource(R.drawable.pp_check), null, Modifier.size(22.dp), colors.greenColor)
                }

                Text(
                    text = if (saving) "Сохраняем…" else "Готово",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (saving) colors.onPrimary else colors.greenColor,
                )
            }
        }
    }
}
