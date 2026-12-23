package com.profpay.feature.wallet.presentation.receive

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.address.WalletAddressQrState
import com.profpay.feature.wallet.presentation.components.address.WalletAddressText
import com.profpay.feature.wallet.presentation.components.address.rememberWalletAddressQr
import com.profpay.feature.wallet.presentation.components.sot.sotTitle
import com.profpay.feature.wallet.presentation.receive.components.ExpandedQr
import com.profpay.feature.wallet.presentation.receive.components.ReceiveActions
import com.profpay.feature.wallet.presentation.receive.components.ReceiveQr
import com.profpay.feature.wallet.presentation.receive.components.ReceiveShareSheet
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.detailStrong
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.paragraph
import com.profpay.core.ui.R as UiR

@Composable
fun ReceiveScreen(
    state: ReceiveState,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    connectionIndicator: @Composable () -> Unit = {},
    afterHeader: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        ReceiveHeader(onBack, connectionIndicator)
        afterHeader()

        when (state) {
            is ReceiveState.Ready -> ReceiveDetails(
                state = state,
                bottomPadding = bottomPadding,
                onCopy = { onCopy(state.cell.address) },
                onShare = { onShare(state.cell.address, state.tokenName) },
            )

            else -> Box(
                Modifier.fillMaxSize().padding(bottom = bottomPadding).padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (state == ReceiveState.Loading) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Text(
                        text = stringResource(R.string.wallet_receive_unavailable),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private enum class Preview { Zoom, Share }

@Composable
private fun ReceiveDetails(
    state: ReceiveState.Ready,
    bottomPadding: Dp,
    onCopy: () -> Unit,
    onShare: () -> Unit,
) {
    val address = state.cell.address
    val title = state.cell.sotTitle()
    val qr = rememberWalletAddressQr(address)
    var preview by rememberSaveable(address) { mutableStateOf<Preview?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val usableHeight = this.maxHeight - bottomPadding
        val compact = usableHeight < 600.dp
        // Оставляем место подписи, полному адресу и кнопкам. На низком экране доступна прокрутка.
        val availableHeight = usableHeight - if (compact) 238.dp else 328.dp
        val qrSize = minOf(this.maxWidth * 0.74f, availableHeight, 340.dp).coerceAtLeast(180.dp)

        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = this.maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(if (compact) 6.dp else 18.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CellLabel(title, state.walletName)

                ReceiveQr(
                    qr = qr,
                    onZoom = { preview = Preview.Zoom },
                    modifier = Modifier.padding(
                        top = if (compact) 14.dp else 24.dp,
                        bottom = if (compact) 17.dp else 28.dp,
                    ).size(qrSize),
                )

                NetworkNotice()
            }

            Column(
                modifier = Modifier.fillMaxWidth()
                    .padding(top = if (compact) 12.dp else 18.dp)
                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .padding(bottom = bottomPadding)
                    .padding(horizontal = 18.dp, vertical = if (compact) 17.dp else 31.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 25.dp),
            ) {
                WalletAddressText(address)
                ReceiveActions(
                    onCopy = onCopy,
                    onShare = {
                        if (qr is WalletAddressQrState.Ready) preview = Preview.Share else onShare()
                    },
                )
            }
        }
    }

    val activePreview = preview ?: return
    if (qr !is WalletAddressQrState.Ready) return

    val dismiss = { preview = null }
    val copy = {
        dismiss()
        onCopy()
    }

    when (activePreview) {
        Preview.Zoom -> ExpandedQr(qr.image, title, address, copy, dismiss)
        Preview.Share -> ReceiveShareSheet(
            image = qr.image,
            title = title,
            address = address,
            onCopy = copy,
            onShare = {
                dismiss()
                onShare()
            },
            onDismiss = dismiss,
        )
    }
}

@Composable
private fun NetworkNotice() {
    val tint = if (MaterialTheme.colorScheme.isGraphite) Color(0xFFBFD4D0) else Color(0xFFE8F0FF)

    Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(UiR.drawable.pp_ui_settings_verified), null, Modifier.size(17.dp), tint)
        Text(
            text = stringResource(R.string.wallet_receive_network_notice),
            style = MaterialTheme.typography.detail,
            color = tint,
        )
    }
}

@Composable
private fun ReceiveHeader(onBack: () -> Unit, connectionIndicator: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(UiR.drawable.pp_ui_back), stringResource(R.string.wallet_action_back), tint = Color.White)
        }
        Text(stringResource(R.string.wallet_receive_title), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
        connectionIndicator()

        Row(
            modifier = Modifier.background(Color.White.copy(alpha = 0.13f), CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(start = 6.dp, end = 11.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(UiR.drawable.pp_ui_trx_tron), null, Modifier.size(20.dp))
            Text(stringResource(R.string.wallet_tron_network), color = Color.White, style = MaterialTheme.typography.detailStrong)
        }
    }
}

@Composable
private fun CellLabel(title: String, walletName: String?) {
    Row(
        modifier = Modifier.zIndex(1f).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)

        if (!walletName.isNullOrBlank()) {
            Spacer(Modifier.size(4.dp).background(Color.White.copy(alpha = 0.75f), CircleShape))
            Text(
                walletName,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.paragraph,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
