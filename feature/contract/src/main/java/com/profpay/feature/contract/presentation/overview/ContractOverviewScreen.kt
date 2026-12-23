package com.profpay.feature.contract.presentation.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.R as UiR
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.domain.contract.model.Deal
import com.profpay.feature.contract.R
import com.profpay.feature.contract.presentation.deal.DealCardState
import com.profpay.feature.contract.presentation.deal.SmartContractButtonType
import com.profpay.feature.contract.presentation.deal.components.DealCard
import com.profpay.feature.contract.presentation.overview.components.ActiveContractHeader
import com.profpay.feature.contract.presentation.overview.components.ContractDealsList
import com.profpay.feature.contract.presentation.overview.components.CreateContractHeader
import com.profpay.feature.contract.presentation.overview.components.EmptyDeals
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Composable
internal fun ContractOverviewScreen(
    overview: ContractOverview?,
    cards: List<DealCardState>,
    onCreate: () -> Unit,
    onReissue: () -> Unit,
    onOpenBot: () -> Unit,
    onCopy: (String) -> Unit,
    onExplorer: (String) -> Unit,
    onDealAction: (SmartContractButtonType, Deal) -> Unit,
    modifier: Modifier = Modifier,
    messages: WalletMessages? = null,
) {
    val colors = MaterialTheme.colorScheme

    CustomScaffoldWallet(modifier = modifier, messages = messages, headerHeight = 340.dp) { bottom ->
        OverviewTitle()
        SuccessCapsuleSpace()

        if (overview == null) {
            Box(Modifier.fillMaxSize().padding(bottom = bottom.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
            return@CustomScaffoldWallet
        }

        val header: @Composable () -> Unit = {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                if (overview.address == null) {
                    CreateContractHeader(overview.walletName, onCreate)
                } else {
                    ActiveContractHeader(overview, overview.address, onCopy, onExplorer, onReissue)
                }
            }
        }

        if (cards.isEmpty()) {
            EmptyOverview(header, onOpenBot, bottom.dp)
        } else {
            ContractDealsList(
                header = header,
                collapseHeader = cards.size > 1,
                bottomPadding = bottom.dp,
            ) {
                item(key = "title") { DealsTitle(onOpenBot) }

                itemsIndexed(cards, key = { _, card -> card.deal.dealId }) { index, card ->
                    DealCard(
                        index = index + 1,
                        card = card,
                        onCopy = onCopy,
                        onExplorer = onExplorer,
                        onAction = onDealAction,
                        modifier = Modifier.background(colors.background)
                            .padding(start = 15.dp, end = 15.dp, bottom = 14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyOverview(
    header: @Composable () -> Unit,
    onOpenBot: () -> Unit,
    bottomPadding: Dp,
) {
    val background = MaterialTheme.colorScheme.background

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minHeight = if (compactScreenHeight) 236.dp else 280.dp
        val cardHeight = (this.maxHeight - bottomPadding - 278.dp).coerceIn(minHeight, 400.dp)

        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = this.maxHeight)) {
            header()
            DealsTitle()

            Box(
                Modifier.fillMaxWidth().background(background)
                    .padding(start = 15.dp, end = 15.dp, bottom = bottomPadding),
            ) {
                EmptyDeals(onOpenBot, Modifier.heightIn(min = cardHeight))
            }

            Spacer(Modifier.fillMaxWidth().weight(1f).background(background))
        }
    }
}

@Composable
private fun DealsTitle(onOpenBot: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth().background(colors.background, SheetShape)
            .padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 2.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Мои сделки",
            style = MaterialTheme.typography.titleMedium,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )

        if (onOpenBot != null) {
            IconButton(onClick = onOpenBot) {
                Icon(
                    painterResource(R.drawable.icon_telegram),
                    "Открыть Telegram-бота",
                    Modifier.size(20.dp),
                    tint = colors.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OverviewTitle() {
    var showHelp by rememberSaveable { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 57.dp).padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Смарт-контракты",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )

        ConnectionCapsule(compact = true)
        IconButton(onClick = { showHelp = true }) {
            Icon(painterResource(UiR.drawable.pp_ui_smart_help), "Как это работает?", Modifier.size(22.dp), tint = Color.White)
        }
    }

    if (showHelp) {
        ModalBottomSheet(onDismissRequest = { showHelp = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) {
                Text("Как это работает?", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Создайте контракт в кошельке. Здесь будут видны его адрес, баланс и количество сделок.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 14.dp),
                )
                Text(
                    text = "Новую сделку создайте в Telegram-боте ProfPay. В разделе «Мои сделки» можно проверить участников, сумму и комиссию.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 20.dp),
                )

                Button(onClick = { showHelp = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Понятно")
                }
            }
        }
    }
}
