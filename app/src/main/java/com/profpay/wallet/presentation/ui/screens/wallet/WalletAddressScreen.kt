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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.components.feature.transaction.TransactionCardType
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.bottomSheet.BottomSheetTransOnGeneralReceipt
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.bottomSheet.bottomSheetRejectReceipt
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressAssetSheet
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressBalance
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.addressIcon
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.horizontalListsTrans.TransactionsHPagerWalletAddressFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.GroupedTransactions
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.SotHeader
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotTitle
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.WalletAddressViewModel

@Composable
fun WalletAddressScreen(
    viewModel: WalletAddressViewModel = hiltViewModel(),
    goToSendWalletAddress: (addressId: Long, tokenName: String) -> Unit,
    goToBack: () -> Unit,
    goToSystemTRX: () -> Unit,
    goToTXDetailsScreen: () -> Unit,
    goToReceive: (addressId: Long, tokenName: String) -> Unit,
) {
    val preferences = sharedPref()
    val address = rememberSaveable { preferences.getString(PrefKeys.ADDRESS_FOR_WALLET_ADDRESS, null).orEmpty() }
    if (address.isBlank()) {
        LaunchedEffect(Unit) { goToBack() }
        return
    }

    var token by rememberSaveable {
        val saved = preferences.getString("token_name", null)
        mutableStateOf(TokenName.entries.firstOrNull { it.tokenName == saved } ?: TokenName.USDT)
    }
    val entry by remember(viewModel, address) {
        viewModel.observeAddress(address)
    }.collectAsStateWithLifecycle(initialValue = null)
    val cells by remember(viewModel, token.blockchainName) {
        viewModel.observeCells(token.blockchainName)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val activated by viewModel.isActivated.collectAsStateWithLifecycle()
    val messages = rememberWalletMessages()

    val connection = LocalConnection.current
    LifecycleResumeEffect(address, connection.issue) {
        val check = if (connection.issue == null) viewModel.checkActivation(address) else null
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
    key(token) {
        val history by remember(viewModel, address, token) {
            viewModel.observeHistory(address, token.tokenName)
        }.collectAsStateWithLifecycle(initialValue = null)
        var selected by remember { mutableStateOf<TransactionSummary?>(null) }

        val (_, openSend) = bottomSheetRejectReceipt(viewModel, entry, messages, token.tokenName)
        val transfer = selected
        val source = entry
        if (transfer != null && source != null) {
            BottomSheetTransOnGeneralReceipt(
                addressWithTokens = source,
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
            onTokenChange = {
                token = it
                preferences.edit { putString("token_name", it.tokenName) }
            },
            onSend = { cell ->
                if (cell.isGeneralAddress) {
                    connection.whenOnline { goToSendWalletAddress(cell.id, token.tokenName) }
                } else {
                    requireActivation { openSend(true) }
                }
            },
            onReceive = { source?.let { goToReceive(it.address.id, token.tokenName) } },
            onDetails = { transaction ->
                preferences.edit { putLong("transaction_id", transaction.transactionId) }
                goToTXDetailsScreen()
            },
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
