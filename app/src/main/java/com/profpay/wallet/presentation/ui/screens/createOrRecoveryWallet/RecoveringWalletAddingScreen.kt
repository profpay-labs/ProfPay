package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.components.custom.SwipeStyle
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.connection.ConnectionSignal
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.MergeApprovalSheet
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.ProfileMergeSheet
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryAddressesSheet
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryLoginSheet
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryPrism
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.activeCellAddresses
import com.profpay.wallet.presentation.ui.feature.settings.ProfileRecoveryFileDialog
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletRefreshIndicator
import com.profpay.wallet.presentation.ui.shared.rememberDocumentLauncher
import com.profpay.wallet.presentation.ui.theme.applyWalletBars
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.widgets.SeedTopBar
import com.profpay.wallet.presentation.viewmodel.createorrecovery.RecoverWalletViewModel
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletAddedViewModel
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState
import com.profpay.wallet.security.WalletDocumentAccess.Request
import com.profpay.wallet.security.WalletDocumentAccess.Session
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private class RecoveryPreview(
    recovery: RecoveryResult.Success?
) {
    val local = recovery is RecoveryResult.Success.Local
    val addresses = recovery?.activeCellAddresses().orEmpty()
}

@Composable
fun RecoveringWalletAddingScreen(
    goToHome: () -> Unit,
    goToBack: () -> Unit,
    viewModel: RecoverWalletViewModel = hiltViewModel(),
    added: WalletAddedViewModel = hiltViewModel(),
    goToRecoveryFile: () -> Unit = goToHome,
) {
    val result by viewModel.recoveryResult.collectAsStateWithLifecycle()
    val state by added.creation.collectAsStateWithLifecycle()

    val recovery = result as? RecoveryResult.Success
    val preview = remember(recovery) { RecoveryPreview(recovery) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val openHome by rememberUpdatedState(goToHome)
    val openRecoveryFile by rememberUpdatedState(goToRecoveryFile)
    val activity = LocalActivity.current as? ComponentActivity
    val resolver = LocalContext.current.contentResolver

    val dark = MaterialTheme.colorScheme.isGraphite

    // На время выхода оставляем в кадре только публичные данные, без материала ключей.
    var outgoing by remember { mutableStateOf<RecoveryPreview?>(null) }
    var pickedFile by remember(recovery) { mutableStateOf<Pair<Request, Uri>?>(null) }
    var fileSession by remember(recovery) { mutableStateOf<Session?>(null) }
    val picker = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())

    LaunchedEffect(pickedFile) {
        val file = pickedFile ?: return@LaunchedEffect
        val access = added.awaitDocumentSession(file.first)
        fileSession = access

        if (access != null) added.awaitDocumentInvalidation(access)
        pickedFile = null
        fileSession = null
    }

    LifecycleResumeEffect(activity, dark) {
        activity?.applyWalletBars(dark, immersive = true)
        onPauseOrDispose { activity?.applyWalletBars(dark) }
    }

    fun back() {
        val current = added.creation.value
        if (outgoing != null || current == WalletCreationState.Saving || current is WalletCreationState.Saved) return

        outgoing = preview
        added.cancelRecovery()
        viewModel.clearRecoveryResult()
        goToBack()
    }

    BackHandler { back() }

    val saved = state as? WalletCreationState.Saved
    LaunchedEffect(saved, lifecycle) {
        if (saved != null) {
            delay((if (saved.needsSelection) 2600L else 900L).milliseconds)
            lifecycle.withResumed {
                outgoing = preview
                viewModel.clearRecoveryResult()
                if (saved.offerRecoveryFile && !saved.needsSelection) openRecoveryFile() else openHome()
            }
        }
    }

    val visible = outgoing ?: preview
    RecoveryConfirmation(
        local = visible.local,
        addresses = visible.addresses,
        state = state,
        onBack = ::back,
        onConfirm = {
            if (outgoing == null && recovery != null && recovery === viewModel.recoveryResult.value) {
                added.onWalletRecoveryClicked(recovery)
            }
        },
        openRecoveryFile = open@{
            val failure = added.creation.value as? WalletCreationState.Failed ?: return@open
            if (pickedFile != null || !failure.canOpenRecoveryFile) return@open

            val request = added.documentLaunched() ?: return@open
            try {
                picker.launch(
                    arrayOf("application/octet-stream", "*/*"),
                    onAbandoned = { added.documentCancelled(request) },
                ) { uri ->
                    if (recovery !== viewModel.recoveryResult.value || added.creation.value !== failure) {
                        added.documentCancelled(request)
                    } else if (added.documentReturned(request)) {
                        fileSession = null
                        pickedFile = uri?.let { request to it }
                    }
                }
            } catch (_: ActivityNotFoundException) {
                added.documentUnavailable()
            } catch (_: SecurityException) {
                added.documentUnavailable()
            }
        },
        onMerge = { offer ->
            if (outgoing == null &&
                recovery is RecoveryResult.Success.Import &&
                recovery === viewModel.recoveryResult.value
            ) {
                added.confirmMerge(recovery, offer)
            }
        },
    )

    val file = pickedFile
    val access = fileSession
    if (file != null && recovery != null && access != null && added.canUseDocument(access) &&
        (state as? WalletCreationState.Failed)?.canOpenRecoveryFile == true
    ) {
        ProfileRecoveryFileDialog(fileToOpen = file.second, dismiss = { pickedFile = null }) { password ->
            pickedFile = null
            added.restoreFromFile(recovery, access, resolver, file.second, password)
        }
    }
}

@Composable
internal fun RecoveryConfirmation(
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
    val connection = LocalConnection.current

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

            ConnectionSignal(
                issue = connection.issue?.takeIf { blocked },
                reason = "Для проверки адресов нужна сеть.",
                modifier = Modifier.padding(horizontal = 16.dp).animateContentSize(tween(220)),
                onDismiss = { blocked = false },
                onRetry = connection.retry,
            )
        }

        RecoveryFooter(
            local = local,
            state = state,
            enabled = ready,
            onConfirm = {
                when {
                    local || connection.issue == null -> onConfirm()
                    connection.profile != null -> connection.details()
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
                actionIcon = R.drawable.pp_forward,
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
            Icon(painterResource(R.drawable.pp_settings_verified), null, Modifier.size(17.dp), Color.White)
            Text(
                text = "Никому не сообщайте seed-фразу",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}
