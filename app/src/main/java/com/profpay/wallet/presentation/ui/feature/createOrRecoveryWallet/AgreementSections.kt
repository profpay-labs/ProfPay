package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotBackground
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotDigit
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.listTitle
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import kotlinx.coroutines.flow.first

internal val agreementSections = listOf(
    R.array.agreement_general,
    R.array.agreement_restrictions,
    R.array.agreement_responsibility,
    R.array.agreement_disclaimer,
    R.array.agreement_privacy,
    R.array.agreement_termination,
    R.array.agreement_disputes,
    R.array.agreement_final,
)

@Composable
internal fun AgreementSections(
    listState: LazyListState,
    expanded: Int,
    onExpand: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale > 1.25f

    Column(
        Modifier.fillMaxSize().walletBackdrop(205.dp).statusBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AgreementHeader(onBack, largeText)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(colors.background)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!largeText) {
                Row(
                    Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, top = 22.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Соглашение",
                        modifier = Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground,
                    )
                    Text(
                        "${agreementSections.size} разделов",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            BoxWithConstraints(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(top = if (largeText) 16.dp else 0.dp),
            ) {
                val rowHeight = (maxHeight / agreementSections.size - 2.dp).coerceIn(50.dp, 64.dp)

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.surface),
                ) {
                    itemsIndexed(agreementSections) { index, resource ->
                        if (index > 0) {
                            HorizontalDivider(Modifier.padding(start = 56.dp, end = 14.dp), color = colors.outlineVariant)
                        }

                        AgreementSection(
                            number = index + 1,
                            paragraphs = stringArrayResource(resource),
                            expanded = expanded == index,
                            onToggle = { onExpand(index) },
                            onExpanded = { listState.animateScrollToItem(index) },
                            modifier = Modifier.heightIn(min = rowHeight),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgreementHeader(onBack: () -> Unit, largeText: Boolean) {
    val dark = MaterialTheme.colorScheme.isGraphite

    BoxWithConstraints(Modifier.widthIn(max = 540.dp).fillMaxWidth()) {
        val art = if (largeText || maxWidth < 360.dp) 72.dp else 104.dp

        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.pp_back), "Назад к приветствию", tint = Color.White)
            }

            Column(Modifier.weight(1f)) {
                BasicText(
                    text = if (largeText) "Соглашение" else "Добро пожаловать\nв ProfPay",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall.copy(color = Color.White),
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 24.sp),
                    maxLines = if (largeText) 1 else 2,
                )

                if (largeText) {
                    Text("${agreementSections.size} разделов", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                }
            }

            if (LocalConnection.current.issue == null) {
                Image(
                    painterResource(if (dark) R.drawable.welcome_stack_mint else R.drawable.welcome_stack_blue),
                    contentDescription = null,
                    modifier = Modifier.size(art, art * 0.9f),
                )
            } else {
                ConnectionCapsule()
            }
        }
    }
}

@Composable
private fun AgreementSection(
    number: Int,
    paragraphs: Array<String>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onExpanded: suspend () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val visibility = remember { MutableTransitionState(expanded) }
    visibility.targetState = expanded

    val rotation = animateFloatAsState(if (expanded) 180f else 0f, tween(240), label = "AgreementChevron")
    val tint by animateColorAsState(
        if (expanded) colors.primary else colors.onSurface,
        tween(200),
        label = "AgreementSectionTitle",
    )

    // При возврате к уже открытому разделу сохраняем позицию чтения.
    LaunchedEffect(expanded) {
        if (expanded && !visibility.currentState) {
            snapshotFlow { visibility.currentState }.first { it }
            onExpanded()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { stateDescription = if (expanded) "Развёрнуто" else "Свёрнуто" }
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Свернуть" else "Развернуть", onClick = onToggle)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier
                .size(32.dp, 29.dp)
                .sotBackground(colors.primaryContainer)
                .sotDigit(number, 0.53f) { colors.primary },
        )

        Text(
            text = paragraphs.first(),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.listTitle.copy(hyphens = Hyphens.Auto, localeList = LocaleList("ru")),
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.35).sp,
            color = tint,
        )

        Icon(
            painterResource(R.drawable.pp_down),
            contentDescription = null,
            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation.value },
            tint = if (expanded) colors.primary else colors.onSurfaceVariant,
        )
    }

    AnimatedVisibility(
        visibleState = visibility,
        enter = expandVertically(tween(265), expandFrom = Alignment.Top) + fadeIn(tween(190)),
        exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) + fadeOut(tween(140)),
    ) {
        Column(
            modifier = Modifier.padding(start = 17.dp, end = 17.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            for (paragraph in paragraphs.drop(1)) {
                Text(
                    text = buildAnnotatedString {
                        append(paragraph)
                        if (paragraph.startsWith("$number.")) {
                            val end = paragraph.indexOf(' ').takeIf { it > 0 } ?: paragraph.length
                            addStyle(SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold), 0, end)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 16.sp,
                        hyphens = Hyphens.Auto,
                        localeList = LocaleList("ru"),
                    ),
                    lineHeight = 1.5.em,
                    color = colors.onSurface,
                )
            }
        }
    }
}
