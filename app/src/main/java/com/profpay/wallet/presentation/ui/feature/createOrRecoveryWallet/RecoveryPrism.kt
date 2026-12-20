package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState

@Composable
internal fun RecoveryPrism(
    local: Boolean,
    state: WalletCreationState,
    addresses: Map<Int, String>,
    onShowAddresses: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val main = addresses[0]

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val viewport = maxHeight
        val compact = maxWidth < 360.dp || viewport < 465.dp || LocalDensity.current.fontScale > 1.2f

        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState(), reverseScrolling = true)
                .heightIn(min = viewport)
                .padding(bottom = if (compact) 10.dp else 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 19.dp, Alignment.CenterVertically),
        ) {
            // Сначала измеряем текст и адрес. Замку достаётся оставшееся место.
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                if (maxHeight >= 64.dp) {
                    val width = minOf(maxWidth * 0.88f, 380.dp, maxHeight * (340f / 300f))
                    RecoveryArtwork(dark, Modifier.width(width))
                }
            }

            RecoveryMessage(local, state, compact, addresses.size)

            if (main != null) {
                RecoveryAddressButton(main, state == WalletCreationState.Ready, onShowAddresses)
            }
        }
    }
}

@Composable
private fun RecoveryArtwork(dark: Boolean, modifier: Modifier = Modifier) {
    val offset = rememberInfiniteTransition(label = "RecoveryLock").animateFloat(
        initialValue = 0f,
        targetValue = -5f,
        animationSpec = infiniteRepeatable(tween(2500), RepeatMode.Reverse),
        label = "LockOffset",
    )

    Box(modifier.aspectRatio(340f / 300f)) {
        Image(
            painterResource(if (dark) R.drawable.recovery_base_mint else R.drawable.recovery_base_blue),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
        )
        Image(
            painterResource(if (dark) R.drawable.recovery_lock_mint else R.drawable.recovery_lock_blue),
            contentDescription = null,
            modifier = Modifier.matchParentSize().graphicsLayer { translationY = offset.value.dp.toPx() },
        )
    }
}

@Composable
private fun RecoveryMessage(local: Boolean, state: WalletCreationState, compact: Boolean, count: Int) {
    AnimatedContent(
        targetState = state,
        transitionSpec = { fadeIn(tween(190, 60)) togetherWith fadeOut(tween(110)) },
        modifier = Modifier.padding(horizontal = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
        label = "RecoveryMessage",
    ) { phase ->
        val title = when (phase) {
            WalletCreationState.Saving -> if (local) "Восстановление" else "Импорт кошелька"
            is WalletCreationState.Saved -> if (local) "Доступ восстановлен" else "Кошелёк добавлен"
            else -> if (local) "Кошелёк найден" else "Фраза проверена"
        }
        val message = when {
            phase is WalletCreationState.Saved && phase.needsSelection -> "Выберите его в списке кошельков."
            phase is WalletCreationState.Saved && phase.offerRecoveryFile -> "Проверяем защиту профиля…"
            phase is WalletCreationState.Saved -> "Открываем кошелёк…"
            phase == WalletCreationState.Saving -> "Сохраняем кошелёк на этом устройстве."
            local && count == 7 -> "Восстановим доступ к семи сотам и истории операций на этом устройстве."
            local -> "Восстановим доступ к сохранённым сотам и истории операций на этом устройстве."
            count == 7 -> "На этом устройстве появится кошелёк с семью адресами TRON."
            else -> "Сверьте главный адрес перед добавлением кошелька на это устройство."
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 13.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.displayMedium.copy(lineBreak = LineBreak.Heading),
                fontSize = if (compact) 26.sp else 31.sp,
                lineHeight = 1.16.em,
                letterSpacing = (-0.045).em,
                textAlign = TextAlign.Center,
                color = Color.White,
            )
            Text(
                text = message,
                modifier = Modifier.widthIn(max = 320.dp),
                style = MaterialTheme.typography.titleSmall.copy(lineBreak = LineBreak.Heading),
                fontSize = if (compact) 15.sp else 17.sp,
                minLines = 2,
                lineHeight = 1.38.em,
                color = Color.White.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun RecoveryAddressButton(address: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Сверить адреса кошелька" }
            .heightIn(min = 48.dp)
            .padding(horizontal = 15.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Image(painterResource(R.drawable.trx_tron), null, Modifier.size(22.dp))
        BasicText(
            text = formatAddress(address, 6),
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodyLarge.copy(color = Color.White, fontWeight = FontWeight.Medium),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(12.sp, 16.sp),
        )
        Icon(painterResource(R.drawable.pp_right), null, Modifier.size(17.dp), Color.White)
    }
}
