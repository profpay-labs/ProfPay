package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.splash.glassCell
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotDigit
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun SeedConfirmationCells(
    questions: List<SeedConfirmation.Question>,
    active: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val vault = stringResource(R.string.vault_path)

    BoxWithConstraints(
        modifier.aspectRatio(390f / 274f).selectableGroup(),
        contentAlignment = Alignment.Center,
    ) {
        val width = maxWidth
        val cell = width * 0.32f

        Spacer(Modifier.size(width * 0.47f).glassCell(dark, vault))
        val sparkle = Modifier.clearAndSetSemantics {}
        Text("✦", sparkle.offset(-8.dp, -width * 0.19f), color = Color.White, fontSize = 17.sp)
        Text("✦", sparkle.offset(13.dp, -width * 0.22f), color = Color.White, fontSize = 10.sp)
        Text("✦", sparkle.offset(y = width * 0.21f), color = Color.White, fontSize = 12.sp)

        questions.forEachIndexed { index, question ->
            val x = if (index % 2 == 0) -0.28f else 0.28f
            val y = if (index < 2) -0.155f else 0.155f

            WordCell(
                question = question,
                selected = active == index,
                width = cell,
                onClick = { onSelect(index) },
                modifier = Modifier.offset(width * x, width * y),
            )
        }
    }
}

@Composable
private fun WordCell(
    question: SeedConfirmation.Question,
    selected: Boolean,
    width: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val ink = if (dark) Color(0xFF095449) else Color(0xFF194BD8)
    val lift = animateFloatAsState(if (selected) 1f else 0f, tween(240), label = "SeedCellLift")
    val answer = question.answer

    Box(
        modifier = modifier
            .size(width, width * (72f / 108f))
            .graphicsLayer { translationY = -size.height * 0.08f * lift.value }
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = "Слово № ${question.position}"
                stateDescription = answer ?: "Не выбрано"
            },
        contentAlignment = Alignment.Center,
    ) {
        // У призмы есть поля под тень и торец. Центр подписи совпадает с центром её верхней грани.
        Spacer(
            Modifier
                .requiredSize(width * (160f / 108f), width * (150f / 108f))
                .glassCell(dark, selection = { lift.value }),
        )

        if (answer == null) {
            Spacer(
                Modifier.fillMaxSize().sotDigit(question.position, 0.41f) {
                    lerp(Color.White, ink, lift.value)
                },
            )
        } else {
            val color = if (selected) ink else Color.White
            val density = LocalDensity.current

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Spacer(Modifier.size(18.dp, 16.dp).sotDigit(question.position, 0.82f) { color })
                    Icon(painterResource(R.drawable.pp_check), null, Modifier.size(14.dp), color)
                }

                BasicText(
                    text = answer,
                    modifier = Modifier.size(width * 0.74f, width * 0.19f),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = color,
                        textAlign = TextAlign.Center,
                        lineHeight = 1.12.em,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = with(density) { 10.dp.toSp() },
                        maxFontSize = with(density) { 18.dp.toSp() },
                    ),
                )
            }
        }
    }
}
