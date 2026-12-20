package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SwipeStyle
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState

@Composable
internal fun ProfileMergeSheet(
    state: WalletCreationState.MergeRequired,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val offer = state.offer
    val colors = MaterialTheme.colorScheme
    val screen = LocalConfiguration.current
    val compact = screen.screenHeightDp < 650 || screen.screenWidthDp < 335

    // Новое предложение требует отдельного жеста, даже если адрес остался прежним.
    key(state) {
        MergeSheet(
            title = "Объединить профили?",
            onCancel = onCancel,
            illustration = { expanded -> MergeWallets(expanded, compact) },
        ) { expanded ->
            Text(
                text = buildAnnotatedString {
                    append("Кошелёк ")
                    withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) {
                        append(formatAddress(state.address, 6))
                    }
                    append(" уже связан с другим профилем.")
                },
                modifier = Modifier.padding(top = 8.dp, bottom = 15.dp),
                style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                color = colors.onSurfaceVariant,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )

            MergeDetails(offer.walletCount)
            MergeWarning(offer)

            val label = if (offer.requiresApproval) "Отправить запрос" else "Объединить профили"
            SwipeToConfirm(
                enabled = expanded,
                label = label,
                actionDescription = if (offer.requiresApproval) "Отправить запрос на объединение" else label,
                onConfirm = onConfirm,
                onAccessibleConfirm = onConfirm,
                style = SwipeStyle.CompactPrimary,
            )
        }
    }
}

@Composable
private fun MergeWallets(expanded: Boolean, compact: Boolean) {
    val width = if (compact) 174.dp else 206.dp
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(320),
        label = "MergeWallets",
    )

    Box(
        modifier = Modifier
            .size(width, width * (114f / 222))
            .graphicsLayer {
                scaleX = .92f + .08f * progress
                scaleY = scaleX
                translationY = (1f - progress) * 6.dp.toPx()
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.pp_merge_wallets), contentDescription = null)

        Box(
            modifier = Modifier
                .offset(y = width * (17f / 222))
                .size(width * (43f / 222))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .14f), CircleShape)
                .background(MaterialTheme.colorScheme.surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.pp_merge), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MergeDetails(count: Int) {
    val colors = MaterialTheme.colorScheme
    val wallets = when {
        count == 1 -> "этот кошелёк"
        count % 100 in 11..14 -> "все $count кошельков"
        count % 10 == 1 -> "все кошельки ($count)"
        count % 10 in 2..4 -> "все $count кошелька"
        else -> "все $count кошельков"
    }

    val local = if (count == 1) {
        "Откроется кошелёк из введённой seed-фразы."
    } else {
        "Откроется только кошелёк из введённой seed-фразы."
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surfaceVariant, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp),
    ) {
        MergeFact(R.drawable.pp_merge, "В текущий профиль", "Перейдут $wallets и история переводов.")
        HorizontalDivider(color = colors.outlineVariant)
        MergeFact(R.drawable.pp_settings_phone, "На этом телефоне", local)
    }
}

@Composable
private fun MergeFact(@DrawableRes icon: Int, title: String, description: String) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(36.dp).background(colors.surface, RoundedCornerShape(12.dp)).padding(8.dp),
            tint = colors.primary,
        )

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontSize = 15.sp, color = colors.onSurface)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MergeWarning(offer: ProfileMergeOffer) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val background = if (dark) Color(0xFF3F2D20) else Color(0xFFFFF2E1)
    val tone = if (dark) Color(0xFFFFC38C) else Color(0xFF904307)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 13.dp, bottom = 17.dp)
            .background(background, RoundedCornerShape(16.dp))
            .padding(horizontal = 13.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(painterResource(R.drawable.pp_security_emergency), null, Modifier.size(18.dp), tint = tone)
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("Объединение необратимо.") }

                if (offer.protectedAfterMerge) {
                    append(" На устройствах другого профиля нужно будет заново подтвердить вход.")
                }

                if (offer.hasRecoveryFile) {
                    append(" Резервный файл другого профиля перестанет действовать.")
                }

                if (offer.keepsRecoveryFile) {
                    append(" Файл этого профиля останется действительным.")
                } else if (offer.protectedAfterMerge) {
                    append(" После объединения создайте новый файл на случай потери телефона.")
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = tone,
        )
    }
}

@Composable
internal fun MergeApprovalSheet(
    failure: WalletCreationState.Failed,
    onCheck: () -> Unit,
    onOpenFile: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val denied = failure.profileAdmission == RestoreAdmission.Denied
    val waiting = failure.profileAdmission == RestoreAdmission.Waiting
    val buttonShape = RoundedCornerShape(16.dp)

    MergeSheet(
        title = failure.title,
        onCancel = onCancel,
        cancelLabel = if (denied) "Вернуться к вводу" else "Отменить импорт",
        illustration = {
            val icon = if (waiting) R.drawable.pp_settings_phone else R.drawable.pp_security_emergency
            val tone = if (denied) colors.error else colors.primary

            Icon(
                painterResource(icon),
                contentDescription = null,
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(68.dp)
                    .background(tone.copy(alpha = .1f), RoundedCornerShape(23.dp))
                    .padding(18.dp),
                tint = tone,
            )
        },
    ) { expanded ->
        Text(
            failure.message,
            modifier = Modifier.padding(top = 10.dp, bottom = 18.dp),
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant,
        )

        if (waiting) {
            Box(Modifier.fillMaxWidth().background(colors.surfaceVariant, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp)) {
                MergeFact(
                    R.drawable.pp_shield,
                    "Проверьте запрос",
                    "Сверьте адрес кошелька и разрешите объединение. Затем вернитесь сюда.",
                )
            }
            Spacer(Modifier.height(18.dp))
        }

        if (failure.retryable && !denied) {
            Button(
                onClick = onCheck,
                enabled = expanded,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = buttonShape,
            ) {
                Text("Проверить подтверждение", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }

            if (failure.allowRecoveryFile) {
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onOpenFile,
                    enabled = expanded,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = buttonShape,
                ) {
                    Icon(painterResource(R.drawable.pp_device_recovery_file), null, Modifier.size(20.dp), tint = colors.primary)
                    Text(
                        "Открыть резервный файл",
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = colors.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MergeSheet(
    title: String,
    onCancel: () -> Unit,
    cancelLabel: String = "Отменить импорт",
    illustration: @Composable (expanded: Boolean) -> Unit,
    content: @Composable (expanded: Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheet,
        containerColor = colors.surface,
        scrimColor = if (colors.isGraphite) Color(0xA6040810) else Color(0x80081731),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        dragHandle = null,
        tonalElevation = 0.dp,
    ) {
        val expanded = sheet.currentValue == SheetValue.Expanded && sheet.targetValue == SheetValue.Expanded

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(start = 19.dp, end = 19.dp, top = 11.dp, bottom = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.size(36.dp, 4.dp).background(colors.outlineVariant, CircleShape))

            Box(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 10.dp), contentAlignment = Alignment.Center) {
                illustration(expanded)
                IconButton(onClick = onCancel, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(
                        painterResource(R.drawable.pp_close),
                        contentDescription = "Закрыть и отменить импорт",
                        modifier = Modifier.size(30.dp).background(colors.surfaceVariant, CircleShape).padding(7.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }

            Text(
                title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                textAlign = TextAlign.Center,
                color = colors.onSurface,
            )
            content(expanded)

            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                Text(cancelLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
