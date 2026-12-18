package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import com.profpay.wallet.presentation.viewmodel.createorrecovery.CreateOrRecoverViewModel

@Composable
fun CreateOrRecoverWalletScreen(
    goToCreateNewWallet: () -> Unit,
    goToRecoverWallet: () -> Unit,
    goToBack: () -> Unit,
    viewModel: CreateOrRecoverViewModel = hiltViewModel(),
) {
    val isFirstStart by viewModel.isFirstStart.collectAsStateWithLifecycle()

    WalletChoiceContent(
        onCreate = goToCreateNewWallet,
        onRecover = goToRecoverWallet,
        onBack = if (isFirstStart) null else goToBack,
    )
}

@Composable
internal fun WalletChoiceContent(
    onCreate: () -> Unit,
    onRecover: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite
    val bottomPadding = getBottomPadding().dp
    val scroll = rememberScrollState()

    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
        val viewportHeight = maxHeight
        val width = maxWidth.coerceAtMost(500.dp)
        val availableHeight = viewportHeight - bottomPadding
        val headerHeight = minOf(width * 0.47f, availableHeight * 0.24f).coerceIn(136.dp, 210.dp)
        val cardHeight = minOf(width * 0.62f, availableHeight * 0.29f).coerceIn(164.dp, 264.dp)

        Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(headerHeight + cardHeight / 2)
                    .prismBackdrop(dark),
            )

            Column(
                modifier = Modifier
                    .widthIn(max = width)
                    .fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .walletNavigationPadding(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    WalletChoiceHeader(onBack, Modifier.heightIn(min = headerHeight))

                    Column(
                        modifier = Modifier.padding(horizontal = width * 0.05f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        WalletChoiceCard(
                            title = "Создать\nкошелёк",
                            description = "Получите новую\nseed-фразу",
                            artwork = if (dark) R.drawable.choice_create_mint else R.drawable.choice_create_blue,
                            onClick = onCreate,
                            minHeight = cardHeight,
                        )

                        WalletChoiceCard(
                            title = "Восстановить\nкошелёк",
                            description = "Используйте свою\nseed-фразу",
                            artwork = if (dark) R.drawable.choice_recover_mint else R.drawable.choice_recover_blue,
                            onClick = onRecover,
                            minHeight = cardHeight,
                        )
                    }
                }

                Row(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 20.dp, vertical = if (availableHeight < 650.dp) 12.dp else 30.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.pp_settings_verified), null, Modifier.size(20.dp), colors.primary)

                    Text(
                        text = "Никому не сообщайте seed-фразу",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletChoiceHeader(onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val compact = LocalDensity.current.fontScale > 1.25f || onBack != null

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = if (onBack == null) 22.dp else 4.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.pp_back), "Назад", tint = Color.White)
            }
        }

        BasicText(
            text = "Добавить\nкошелёк",
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.displayMedium.copy(
                color = Color.White,
                lineHeight = 1.12.em,
                letterSpacing = (-0.035).em,
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 33.sp),
            maxLines = 2,
        )

        if (LocalConnection.current.issue == null) {
            Image(
                painterResource(if (dark) R.drawable.welcome_stack_mint else R.drawable.welcome_stack_blue),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth(if (compact) 0.29f else 0.38f),
            )
        } else {
            ConnectionCapsule()
        }
    }
}

@Composable
private fun WalletChoiceCard(
    title: String,
    description: String,
    @DrawableRes artwork: Int,
    onClick: () -> Unit,
    minHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale > 1.25f
    val compact = minHeight < 210.dp

    val inset = if (compact) 16.dp else 22.dp
    val arrowSize = if (compact) 40.dp else 46.dp

    val shape = MaterialTheme.shapes.extraLarge
    val shadow = if (colors.isGraphite) Color(0x66000000) else Color(0x36183685)

    // При крупном шрифте иллюстрация переходит в ряд со стрелкой, оставляя тексту всю ширину.
    val artSize = if (largeText) 86.dp else minHeight * 0.7f
    val glow = if (colors.isGraphite) Color(0xFF19473F) else Color(0xFFDCEAFF)
    val gradient = if (colors.isGraphite) {
        Brush.linearGradient(listOf(Color(0xFF90F5D2), Color(0xFF67DBB6)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF376FFF), Color(0xFF194BD8)))
    }

    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.982f else 1f, tween(150), label = "WalletChoicePress")

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }.shadow(6.dp, shape, ambientColor = shadow, spotColor = shadow)
            .semantics { role = Role.Button },
        onClick = onClick,
        interactionSource = interactions,
        shape = shape,
        color = colors.surface,
    ) {
        Box(
            modifier = Modifier.drawWithCache {
                val light = Brush.radialGradient(
                    colors = listOf(glow, glow.copy(alpha = 0f)),
                    center = Offset(size.width * 1.06f, size.height * 0.94f),
                    radius = size.width * 0.62f,
                )

                onDrawBehind { drawRect(light) }
            },
        ) {
            Column(
                Modifier
                    .heightIn(min = minHeight)
                    .padding(start = inset, end = if (largeText) inset else artSize, top = inset, bottom = inset),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
                    BasicText(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = colors.onSurface,
                            lineHeight = 1.1.em,
                            letterSpacing = (-0.034).em,
                        ),
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 15.sp,
                            maxFontSize = if (compact) 20.sp else 24.sp,
                        ),
                        maxLines = 2,
                    )

                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = if (compact) 14.sp else 15.sp,
                        lineHeight = 1.34.em,
                        color = colors.onSurfaceVariant,
                    )
                }

                Box(
                    Modifier
                        .padding(top = if (largeText) artSize - arrowSize else 8.dp)
                        .size(arrowSize)
                        .background(gradient, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.pp_forward), null, Modifier.size(22.dp), colors.onPrimary)
                }
            }

            Image(
                painterResource(artwork),
                contentDescription = null,
                modifier = Modifier
                    .align(if (largeText) Alignment.BottomEnd else Alignment.CenterEnd)
                    .padding(end = if (largeText) inset else 2.dp, bottom = if (largeText) inset else 0.dp)
                    .size(artSize),
            )
        }
    }
}

@Composable
fun TitleCreateOrRecoveryWalletFeature(
    title: String,
    bottomContent: (@Composable () -> Unit)? = null,
    goToBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().walletBackdrop(184.dp).imePadding()) {
        CustomTopAppBar(title = title, goToBack = goToBack)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (bottomContent == null) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .walletNavigationPadding()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                ) {
                    content()
                }
                return@Surface
            }

            Column(
                modifier = Modifier.walletNavigationPadding().padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.fillMaxWidth().weight(1f)) {
                    content()
                }
                bottomContent()
            }
        }
    }
}
