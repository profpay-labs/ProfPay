package com.profpay.feature.onboarding.presentation.recovery

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.feature.onboarding.presentation.components.LocalOnboardingConnection
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.feature.onboarding.presentation.seed.SeedTopBar
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.components.custom.SwipeStyle
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletRefreshIndicator
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
fun RecoveryConfirmationScreen(
    local: Boolean,
    addresses: Map<Int, String>,
    state: WalletCreationState,
    onBack: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    openRecoveryFile: (() -> Unit)? = null,
    onMerge: ((WalletCreationState.MergeRequired) -> Unit)? = null,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val connection = LocalOnboardingConnection.current

    val main = addresses[0]
    val ready = state == WalletCreationState.Ready && main != null

    var showAddresses by rememberSaveable { mutableStateOf(false) }
    var blocked by remember(connection.issue, ready) { mutableStateOf(false) }

    BackHandler(enabled = blocked) { blocked = false }

    Column(
        modifier = modifier
            .fillMaxSize()
            .prismBackdrop(dark)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .walletNavigationPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SeedTopBar(step = 2, compact = true, onBack = onBack, backEnabled = ready) {
            BasicText(
                text = "Восстановление",
                style = MaterialTheme.typography.titleSmall.copy(color = Color.White),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(10.sp, 16.sp),
            )
        }

        // Подсказка занимает место между адресом и свайпом. Иллюстрация подстраивается по высоте.
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            RecoveryPrism(
                local = local,
                state = state,
                addresses = addresses,
                onShowAddresses = { showAddresses = true },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )

            connection.warning(
                blocked,
                "Для проверки адресов нужна сеть.",
                { blocked = false },
                Modifier.padding(horizontal = 16.dp).animateContentSize(tween(220)),
            )
        }

        RecoveryFooter(
            local = local,
            state = state,
            enabled = ready,
            onConfirm = {
                when {
                    local || connection.issue == null -> onConfirm()
                    connection.profileDetails != null -> connection.profileDetails.invoke()
                    else -> blocked = true
                }
            },
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
        )
    }

    val failure = state as? WalletCreationState.Failed
    val login = failure?.takeIf { it.profileAdmission != null && !it.mergeApproval }

    if (openRecoveryFile != null && (login != null || state == WalletCreationState.Saving)) {
        // Пока сервер проверяет вход, оставляем открытым то же окно без повторного появления.
        var checking by remember(main) { mutableStateOf<WalletCreationState.Failed?>(null) }
        val approval = login ?: checking

        if (approval != null) {
            RecoveryLoginSheet(
                address = main,
                failure = approval,
                checking = state == WalletCreationState.Saving,
                onCheck = {
                    checking = approval
                    onConfirm()
                },
                onOpenFile = {
                    checking = null
                    openRecoveryFile()
                },
                onCancel = {
                    if (state == WalletCreationState.Saving) checking = null else onBack()
                },
            )
        }
    } else if (state is WalletCreationState.MergeRequired) {
        val confirm = requireNotNull(onMerge)
        ProfileMergeSheet(state, onConfirm = { confirm(state) }, onCancel = onBack)
    } else if (failure != null || main == null && state == WalletCreationState.Ready) {
        if (failure?.mergeApproval == true && openRecoveryFile != null) {
            MergeApprovalSheet(
                failure = failure,
                onCheck = onConfirm,
                onOpenFile = openRecoveryFile,
                onCancel = onBack,
            )
        } else {
            PrismError(
                title = failure?.title ?: "Не удалось восстановить кошелёк",
                message = failure?.message ?: "Для восстановления введите seed-фразу заново.",
                actionLabel = if (failure?.retryable == true) "Повторить" else "Вернуться к вводу",
                actionIcon = UiR.drawable.pp_ui_forward,
                onAction = if (failure?.retryable == true) onConfirm else onBack,
                onDismiss = onBack,
            )
        }
    } else if (showAddresses && ready) {
        RecoveryAddressesSheet(addresses, onDismiss = { showAddresses = false })
    }
}

@Composable
private fun RecoveryFooter(
    local: Boolean,
    state: WalletCreationState,
    enabled: Boolean,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = { fadeIn(tween(180, 90)) togetherWith fadeOut(tween(120)) },
            contentAlignment = Alignment.Center,
            label = "RecoveryAction",
        ) { phase ->
            if (phase != WalletCreationState.Saving && phase !is WalletCreationState.Saved) {
                SwipeToConfirm(
                    enabled = enabled,
                    label = if (local) "Сдвиньте для восстановления" else "Сдвиньте для импорта",
                    actionDescription = if (local) "Восстановить кошелёк" else "Добавить кошелёк",
                    onConfirm = onConfirm,
                    onAccessibleConfirm = onConfirm,
                    style = SwipeStyle.Frosted,
                )
            } else {
                val saving = phase == WalletCreationState.Saving
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .background(if (dark) Color(0xFFDFFFF5) else Color.White, CircleShape),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (saving) {
                        WalletRefreshIndicator(true, 0f, Modifier.size(28.dp))
                    }
                    Text(
                        text = when {
                            !saving -> "Готово"
                            local -> "Восстанавливаем…"
                            else -> "Добавляем…"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (dark) Color(0xFF086454) else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(painterResource(UiR.drawable.pp_ui_settings_verified), null, Modifier.size(17.dp), Color.White)
            Text(
                text = "Никому не сообщайте seed-фразу",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}
