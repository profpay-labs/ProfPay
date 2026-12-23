package com.profpay.feature.wallet.presentation.sots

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.sots.components.SotPrismGrid
import com.profpay.feature.wallet.presentation.sots.components.SotsAddressSheet
import com.profpay.feature.wallet.presentation.sots.components.SotsHeader
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SotsScreen(
    addresses: List<AddressWithTokensLocal>?,
    token: TokenType,
    onTokenChange: (TokenType) -> Unit,
    onBack: () -> Unit,
    onAddress: (WalletAddressLocal) -> Unit,
    onReceive: (WalletAddressLocal) -> Unit,
    onReplace: (WalletAddressLocal) -> Unit,
    onArchive: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    connectionIndicator: @Composable () -> Unit = {},
) {
    val scaffold = rememberBottomSheetScaffoldState()
    val sheet = scaffold.bottomSheetState
    val scope = rememberCoroutineScope()
    val expanded = sheet.targetValue == SheetValue.Expanded

    val balance = remember(addresses, token) { addresses?.let { WalletSotsBalance(it, token) } }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .walletBackdrop(510.dp)
            .statusBarsPadding(),
    ) {
        SotsHeader(
            token = token,
            onTokenChange = onTokenChange,
            onBack = { if (expanded) collapse() else onBack() },
            connectionIndicator = connectionIndicator,
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val availableHeight = (this.maxHeight - bottomPadding).coerceAtLeast(0.dp)
            val compact = availableHeight < 540.dp
            val spacing = if (compact) 104.dp else 140.dp

            val mapWidth = minOf(
                this.maxWidth - 36.dp,
                330.dp,
                ((availableHeight - spacing - 120.dp) * (360f / 265f)).coerceAtLeast(216.dp),
            )
            val mapHeight = mapWidth * (265f / 360f)

            val peek = (availableHeight - spacing - mapHeight).coerceAtLeast(minOf(120.dp, availableHeight * 0.45f))

            BottomSheetScaffold(
                scaffoldState = scaffold,
                containerColor = Color.Transparent,
                sheetPeekHeight = peek + bottomPadding,
                sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                sheetContainerColor = MaterialTheme.colorScheme.background,
                sheetDragHandle = null,
                sheetContent = {
                    SotsAddressSheet(
                        cells = cells,
                        selectedIndex = selectedIndex,
                        token = token,
                        expanded = expanded,
                        peekHeight = peek,
                        bottomPadding = bottomPadding,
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
                        text = balance?.total ?: stringResource(R.string.wallet_sots_balance_loading, token.tokenName),
                        modifier = Modifier.heightIn(min = if (compact) 64.dp else 80.dp),
                    )

                    SotPrismGrid(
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
            dialogTitle = stringResource(R.string.wallet_sots_main_address),
            dialogText = stringResource(R.string.wallet_sots_main_address_description),
            textConfirmButton = stringResource(R.string.wallet_sots_receive_anyway),
            textDismissButton = stringResource(R.string.wallet_sots_back_to_grid),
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
        Text(
            text = stringResource(R.string.wallet_sots_total_balance),
            color = Color.White.copy(alpha = 0.83f),
            style = MaterialTheme.typography.bodyMedium,
        )
        BasicText(
            text = text,
            style = MaterialTheme.typography.displayMedium.copy(color = Color.White, textAlign = TextAlign.Center),
            autoSize = PreferSingleLine(maxFontSize = 30.sp, minFontSize = 14.sp),
        )
    }
}
