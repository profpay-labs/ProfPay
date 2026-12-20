package com.profpay.wallet.presentation.ui.feature.wallet.receiveFromWalletSots

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotTitle
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.detailStrong
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.paragraph
import com.profpay.wallet.presentation.viewmodel.wallet.ReceiveState

private val ActionShadow = Color(0x46213A61)
private val ActionShape = RoundedCornerShape(17.dp)

@Composable
internal fun ReceiveContent(
    state: ReceiveState,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    messages: WalletMessages? = null,
) {
    CustomScaffoldWallet(modifier, messages = messages, headerHeight = 560.dp) { bottom ->
        Column(
            Modifier.fillMaxSize().statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            ReceiveHeader(onBack)
            SuccessCapsuleSpace()

            when (state) {
                is ReceiveState.Ready -> ReceiveDetails(
                    state = state,
                    bottomPadding = bottom.dp,
                    onCopy = { onCopy(state.cell.address) },
                    onShare = { onShare(state.cell.address, state.tokenName) },
                )
                else -> Box(
                    Modifier.fillMaxSize().padding(bottom = bottom.dp).padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state == ReceiveState.Loading) {
                        CircularProgressIndicator(color = Color.White)
                    } else {
                        Text("Адрес недоступен. Выберите соту заново.", color = Color.White, textAlign = TextAlign.Center)
                    }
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
    val title = state.cell.sotTitle
    val qr = rememberReceiveQr(address)
    var preview by rememberSaveable(address) { mutableStateOf<Preview?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val usableHeight = maxHeight - bottomPadding
        val compact = usableHeight < 600.dp
        // Оставляем место подписи, полному адресу и кнопкам. На низком экране доступна прокрутка.
        val availableHeight = usableHeight - if (compact) 238.dp else 328.dp
        val qrSize = minOf(maxWidth * 0.74f, availableHeight, 340.dp).coerceAtLeast(180.dp)

        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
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
                ReceiveAddress(address)
                ReceiveActions(
                    onCopy = onCopy,
                    onShare = {
                        if (qr is ReceiveQrState.Ready) preview = Preview.Share else onShare()
                    },
                )
            }
        }
    }

    val activePreview = preview ?: return
    if (qr !is ReceiveQrState.Ready) return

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
        Icon(painterResource(R.drawable.pp_settings_verified), null, Modifier.size(17.dp), tint)
        Text(
            text = "Используйте только сеть TRON",
            style = MaterialTheme.typography.detail,
            color = tint,
        )
    }
}

@Composable
internal fun ReceiveActions(onCopy: () -> Unit, onShare: () -> Unit, shareLabel: String = "Поделиться адресом") {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CopyAddressButton(onCopy, Modifier.weight(1f))

        IconButton(
            onClick = onShare,
            modifier = Modifier.size(54.dp)
                .shadow(4.dp, ActionShape, ambientColor = ActionShadow, spotColor = ActionShadow)
                .background(if (colors.isGraphite) Color(0xFF2C3236) else colors.surface),
        ) {
            Icon(painterResource(R.drawable.pp_share), shareLabel, Modifier.size(20.dp), tint = colors.primary)
        }
    }
}

@Composable
private fun ReceiveHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.pp_back), "Назад", tint = Color.White)
        }
        Text("Получить", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)
        ConnectionCapsule(compact = true)

        Row(
            modifier = Modifier.background(Color.White.copy(alpha = 0.13f), CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                .padding(start = 6.dp, end = 11.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.trx_tron), null, Modifier.size(20.dp))
            Text("TRON", color = Color.White, style = MaterialTheme.typography.detailStrong)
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

@Composable
internal fun ReceiveAddress(address: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val highlight = SpanStyle(color = colors.primary, fontWeight = FontWeight.Bold)
    val split = address.length / 2

    // Перенос нужен только при выводе. Для чтения вслух и копирования сохраняем исходную строку.
    val display = buildAnnotatedString {
        append(address.take(split))
        append('\n')
        append(address.drop(split))
        addStyle(highlight, 0, 5)
        addStyle(highlight, length - 5, length)
    }

    BasicText(
        text = display,
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = address },
        style = MaterialTheme.typography.bodyMedium.copy(
            color = colors.onBackground,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.045.em,
            textDirection = TextDirection.Ltr,
            lineHeight = 1.45.em,
            textAlign = TextAlign.Center,
        ),
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 20.sp),
        maxLines = 2,
    )
}

@Composable
internal fun CopyAddressButton(onCopy: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val gradient = if (colors.isGraphite) {
        Brush.linearGradient(listOf(Color(0xFFA0F7D8), Color(0xFF66DEB6)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF3C72FA), Color(0xFF184BD3)))
    }

    Row(
        modifier = modifier
            .shadow(4.dp, ActionShape, ambientColor = ActionShadow, spotColor = ActionShadow)
            .background(gradient)
            .clickable(role = Role.Button, onClick = onCopy)
            .heightIn(min = 54.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.pp_copy), null, Modifier.size(20.dp), tint = colors.onPrimary)
        Text(
            text = "Скопировать адрес",
            style = MaterialTheme.typography.compactAction,
            color = colors.onPrimary,
            textAlign = TextAlign.Center,
        )
    }
}
