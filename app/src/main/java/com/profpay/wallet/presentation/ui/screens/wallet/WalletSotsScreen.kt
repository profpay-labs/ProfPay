package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.HexagonsFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.SheetContentForWalletSotsFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.SotBalance
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.WalletSotsBalance
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.WalletSotsHeader
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.WalletSotViewModel
import kotlinx.coroutines.launch

@Composable
fun WalletSotsScreen(
    goToBack: () -> Unit,
    goToReceive: (addressId: Long, tokenName: String) -> Unit,
    goToWalletAddress: () -> Unit,
    goToWalletArchivalSots: () -> Unit,
    viewModel: WalletSotViewModel = hiltViewModel(),
) {
    val preferences = sharedPref()
    var token by remember {
        val saved = preferences.getString("token_name", null)
        mutableStateOf(TokenName.entries.firstOrNull { it.tokenName == saved } ?: TokenName.USDT)
    }

    val addresses by remember(viewModel, token.blockchainName) {
        viewModel.getAddressesSotsWithTokensByBlockchain(token.blockchainName)
    }.observeAsState()
    val connection = LocalConnection.current
    val balance = remember(addresses, token) { addresses?.let { WalletSotsBalance(it, token) } }

    val replacementError by viewModel.replacementError.collectAsStateWithLifecycle()
    replacementError?.let { message ->
        PrismError(
            title = "Не удалось подтвердить замену",
            message = message,
            actionLabel = "Понятно",
            onAction = viewModel::clearError,
            onDismiss = viewModel::clearError,
        )
    }

    WalletSotsContent(
        balance = balance,
        token = token,
        onTokenChange = {
            token = it
            preferences.edit { putString("token_name", it.tokenName) }
        },
        onBack = goToBack,
        onAddress = { address ->
            preferences.edit { putString(PrefKeys.ADDRESS_FOR_WALLET_ADDRESS, address.address) }
            goToWalletAddress()
        },
        onReceive = { address -> goToReceive(address.id, token.tokenName) },
        onReplace = { cell -> connection.whenOnline { viewModel.creationOfANewCell(cell) } },
        onArchive = goToWalletArchivalSots,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletSotsContent(
    balance: WalletSotsBalance?,
    token: TokenName,
    onTokenChange: (TokenName) -> Unit,
    onBack: () -> Unit,
    onAddress: (WalletAddressLocal) -> Unit,
    onReceive: (WalletAddressLocal) -> Unit,
    onReplace: (WalletAddressLocal) -> Unit,
    onArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scaffold = rememberBottomSheetScaffoldState()
    val sheet = scaffold.bottomSheetState
    val scope = rememberCoroutineScope()
    val expanded = sheet.targetValue == SheetValue.Expanded

    val cells = balance?.cells.orEmpty()
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    var warningFor by rememberSaveable { mutableStateOf<Long?>(null) }

    fun receive(cell: SotBalance) {
        if (cell.isMain) warningFor = cell.address.id else onReceive(cell.address)
    }

    fun collapse() {
        scope.launch { sheet.partialExpand() }
    }

    BackHandler(enabled = expanded) { collapse() }

    val bottom = getBottomPadding().dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .walletBackdrop(510.dp)
            .statusBarsPadding(),
    ) {
        WalletSotsHeader(token, onTokenChange, onBack = { if (expanded) collapse() else onBack() })

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val availableHeight = (maxHeight - bottom).coerceAtLeast(0.dp)
            val compact = availableHeight < 540.dp
            val spacing = if (compact) 104.dp else 140.dp

            val mapWidth = minOf(
                maxWidth - 36.dp,
                330.dp,
                ((availableHeight - spacing - 120.dp) * (360f / 265f)).coerceAtLeast(216.dp),
            )
            val mapHeight = mapWidth * (265f / 360f)

            val peek = (availableHeight - spacing - mapHeight).coerceAtLeast(minOf(120.dp, availableHeight * 0.45f))

            BottomSheetScaffold(
                scaffoldState = scaffold,
                containerColor = Color.Transparent,
                sheetPeekHeight = peek + bottom,
                sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                sheetContainerColor = MaterialTheme.colorScheme.background,
                sheetDragHandle = null,
                sheetContent = {
                    SheetContentForWalletSotsFeature(
                        cells = cells,
                        selectedIndex = selectedIndex,
                        token = token,
                        expanded = expanded,
                        peekHeight = peek,
                        onToggle = { if (expanded) collapse() else scope.launch { sheet.expand() } },
                        onAddress = { onAddress(it.address) },
                        onReceive = ::receive,
                        onReplace = { onReplace(it.address) },
                        onArchive = onArchive,
                    )
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(availableHeight - peek)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SotsTotal(
                        text = balance?.total ?: "— ${token.tokenName}",
                        modifier = Modifier.heightIn(min = if (compact) 64.dp else 80.dp),
                    )

                    HexagonsFeature(
                        cells = cells,
                        selectedIndex = selectedIndex,
                        onCellClick = { cell ->
                            if (cell.index == selectedIndex) receive(cell) else selectedIndex = cell.index
                        },
                        modifier = Modifier.padding(top = if (compact) 10.dp else 16.dp, bottom = 28.dp).width(mapWidth),
                    )
                }
            }
        }
    }

    val main = cells.firstOrNull { it.isMain && it.address.id == warningFor }
    if (main != null) {
        AlertDialogWidget(
            onDismissRequest = { warningFor = null },
            onConfirmation = {
                warningFor = null
                onReceive(main.address)
            },
            dialogTitle = "Главный адрес",
            dialogText = "Для пополнения лучше выбрать дополнительную соту. После AML-проверки средства можно перевести на главную.",
            textConfirmButton = "Всё равно открыть",
            textDismissButton = "Вернуться к сотам",
        )
    }
}

@Composable
private fun SotsTotal(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Text("Баланс всех сот", color = Color.White.copy(alpha = 0.83f), style = MaterialTheme.typography.bodyMedium)
        BasicText(
            text = text,
            style = MaterialTheme.typography.displayMedium.copy(color = Color.White, textAlign = TextAlign.Center),
            autoSize = PreferSingleLine(maxFontSize = 30.sp, minFontSize = 14.sp),
        )
    }
}
