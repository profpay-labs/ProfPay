package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.components.feature.transaction.TransactionCardType
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.bottomSheet.BottomSheetTransOnGeneralReceipt
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressAssetSheet
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressBalance
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.addressIcon
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.horizontalListsTrans.TransactionsHPagerWalletAddressFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.GroupedTransactions
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.SotHeader
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotTitle
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.WalletAddressState
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.WalletAddressViewModel

@Composable
fun WalletAddressScreen(
    viewModel: WalletAddressViewModel = hiltViewModel(),
    goToSendWalletAddress: (addressId: Long, tokenName: String) -> Unit,
    goToBack: () -> Unit,
    goToSystemTRX: () -> Unit,
    goToTXDetailsScreen: (Long) -> Unit,
    goToReceive: (addressId: Long, tokenName: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selectedAddress = state
    if (selectedAddress !is WalletAddressState.Ready) {
        WalletItemStatus(
            title = "Сота",
            unavailableMessage = "Эта сота недоступна в выбранном кошельке.",
            loading = selectedAddress == WalletAddressState.Loading,
            onBack = goToBack,
        )
        return
    }

    val entry = selectedAddress.entry
    val walletId = entry.address.walletId
    var token by rememberSaveable {
        mutableStateOf(TokenName.entries.firstOrNull { it.tokenName == viewModel.initialTokenName } ?: TokenName.USDT)
    }
    val cells by remember(viewModel, walletId, token.blockchainName) {
        viewModel.observeCells(walletId, token.blockchainName)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val activated by viewModel.isActivated.collectAsStateWithLifecycle()
    val messages = rememberWalletMessages()

    val connection = LocalConnection.current
    LifecycleResumeEffect(entry.address.id, connection.issue) {
        val check = if (connection.issue == null) viewModel.checkActivation() else null
        onPauseOrDispose { check?.cancel() }
    }

    fun requireActivation(action: () -> Unit) {
        if (connection.issue != null) return connection.details()

        when (activated) {
            true -> action()
            null -> messages.signal(
                "Проверка адреса", "Пока нет данных об активации. Попробуйте ещё раз.",
            )
            false -> messages.signal(
                title = "Перевод валюты невозможен",
                message = "Для активации адреса отправьте на него 1 TRX через «Системный TRX».",
                action = SignalAction("Перейти", goToSystemTRX),
            )
        }
    }

    // При смене актива не показываем предыдущую историю и не переносим сумму из формы перевода.
    key(entry.address.id, token) {
        val history by remember(viewModel, walletId, token) {
            viewModel.observeHistory(walletId, token.tokenName)
        }.collectAsStateWithLifecycle(initialValue = null)
        var selected by remember { mutableStateOf<TransactionSummary?>(null) }

        val transfer = selected
        if (transfer != null) {
            BottomSheetTransOnGeneralReceipt(
                addressWithTokens = entry,
                transaction = transfer,
                messages = messages,
                onDismiss = { selected = null },
            )
        }

        WalletAddressContent(
            entry = entry,
            cells = cells,
            token = token,
            history = history,
            messages = messages,
            onBack = goToBack,
            onTokenChange = { token = it },
            onSend = { cell ->
                requireActivation { goToSendWalletAddress(cell.id, token.tokenName) }
            },
            onReceive = { goToReceive(entry.address.id, token.tokenName) },
            onDetails = { goToTXDetailsScreen(it.transactionId) },
            onAccept = { transaction ->
                requireActivation { selected = transaction }
            },
        )
    }
}

@Composable
internal fun WalletAddressContent(
    entry: AddressWithTokensLocal?,
    cells: Map<String, WalletAddressLocal>,
    token: TokenName,
    history: GroupedTransactions?,
    onBack: () -> Unit,
    onTokenChange: (TokenName) -> Unit,
    onSend: (WalletAddressLocal) -> Unit,
    onReceive: () -> Unit,
    onDetails: (TransactionSummary) -> Unit,
    onAccept: (TransactionSummary) -> Unit,
    modifier: Modifier = Modifier,
    messages: WalletMessages? = null,
) {
    val cell = entry?.address
    val available = entry?.tokens?.firstOrNull { it.tokenName == token.tokenName }?.availableBalance
    var choosingAsset by remember { mutableStateOf(false) }
    var warnBeforeReceive by remember(cell?.id) { mutableStateOf(false) }

    CustomScaffoldWallet(modifier, messages = messages, headerHeight = 340.dp) { bottom ->
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
            val minHeight = 480.dp * LocalDensity.current.fontScale.coerceAtLeast(1f) + bottom.dp
            val layout = if (maxHeight < minHeight) {
                Modifier.verticalScroll(rememberScrollState()).height(minHeight)
            } else {
                Modifier.fillMaxSize()
            }

            Column(layout) {
                SotHeader(
                    title = cell?.sotTitle ?: "Сота",
                    token = token,
                    iconRes = token.addressIcon,
                    onBack = onBack,
                    onChooseToken = { choosingAsset = true },
                )

                SuccessCapsuleSpace()

                if (cell != null) {
                    AddressBalance(
                        cell = cell,
                        token = token,
                        available = available,
                        onSend = { onSend(cell) },
                        onReceive = { if (cell.isGeneralAddress) warnBeforeReceive = true else onReceive() },
                        modifier = Modifier.padding(bottom = 22.dp),
                    )
                }

                CustomBottomCard(
                    modifier = Modifier.weight(1f),
                    modifierColumn = Modifier.padding(top = 16.dp),
                ) {
                    TransactionsHPagerWalletAddressFeature(
                        groupedTransactions = history,
                        card = cell?.let { TransactionCardType.WA(it, cells, onDetails, onAccept) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    if (choosingAsset) {
        AddressAssetSheet(
            selected = token,
            onSelect = {
                choosingAsset = false
                if (it != token) onTokenChange(it)
            },
            onDismiss = { choosingAsset = false },
        )
    }

    if (warnBeforeReceive) {
        AlertDialogWidget(
            onDismissRequest = { warnBeforeReceive = false },
            onConfirmation = {
                warnBeforeReceive = false
                onReceive()
            },
            dialogTitle = "Главный адрес",
            dialogText = "Для пополнения лучше выбрать дополнительную соту. После AML-проверки средства можно перевести на главную.",
            textConfirmButton = "Всё равно открыть",
            textDismissButton = "Закрыть",
        )
    }
}
