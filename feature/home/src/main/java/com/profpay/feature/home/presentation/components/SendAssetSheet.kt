package com.profpay.feature.home.presentation.components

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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.feature.home.R
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.sendAssetBackdrop
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.math.BigDecimal
import kotlinx.coroutines.launch
import com.profpay.core.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendAssetSheet(
    tokens: List<TokenLocal>,
    rate: BigDecimal,
    hidden: Boolean,
    onDismiss: () -> Unit,
    onSelect: (addressId: Long, tokenName: String) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    val shape = RoundedCornerShape(30.dp)
    val bottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    val edge = if (dark) Color(0x3BCAFFEB) else Color(0x4AE3F2FF)

    val available = tokens.mapNotNull { token ->
        if (token.availableBalance.signum() <= 0) return@mapNotNull null
        val asset = TokenType.entries.firstOrNull { it.tokenName == token.tokenName } ?: return@mapNotNull null

        token to asset.homeIcon
    }

    fun close(selection: TokenLocal? = null) {
        if (closing) return
        closing = true

        scope.launch {
            try {
                sheet.hide()
                onDismiss()
                if (selection != null) onSelect(selection.addressId, selection.tokenName)
            } finally {
                closing = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 10.dp),
        shape = RectangleShape,
        containerColor = Color.Transparent,
        scrimColor = if (dark) Color(0x8A01070C) else Color(0x700A142D),
        dragHandle = null,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Отступ входит в высоту содержимого, по которой Material 3 ставит панель у нижнего края.
                .padding(bottom = bottomInset + 6.dp)
                .clip(shape)
                .sendAssetBackdrop(dark)
                .border(1.dp, edge, shape)
                .verticalScroll(rememberScrollState())
                .padding(start = 13.dp, end = 13.dp, bottom = 14.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(27.dp), contentAlignment = Alignment.Center) {
                Spacer(Modifier.size(39.dp, 4.dp).background(edge, CircleShape))
            }

            SendAssetHeader(available.isNotEmpty(), onClose = { close() })

            if (available.isEmpty()) {
                EmptyAssets()
            } else {
                Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    available.forEach { (token, icon) ->
                        SendAssetRow(token, icon, rate, hidden, onClick = { close(token) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SendAssetHeader(hasAssets: Boolean, onClose: () -> Unit) {
    val dark = MaterialTheme.colorScheme.isGraphite

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val space = this.maxWidth.value / LocalDensity.current.fontScale
        val showPrism = hasAssets && space >= 185f
        val prismWidth = if (space >= 315f) 113.dp else this.maxWidth * 0.30f

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (hasAssets) 78.dp else 44.dp)
                .padding(start = if (space >= 315f) 9.dp else 5.dp, end = 43.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                BasicText(
                    text = stringResource(R.string.home_send),
                    style = MaterialTheme.typography.headlineSmall.copy(color = Color.White),
                    autoSize = PreferSingleLine(maxFontSize = 25.sp, minFontSize = 14.sp),
                )
                if (hasAssets) {
                    BasicText(
                        text = stringResource(R.string.home_select_asset),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (dark) Color(0xFFCCF9EC) else Color(0xFFDAE9FF),
                        ),
                        autoSize = PreferSingleLine(maxFontSize = 14.sp, minFontSize = 11.sp),
                    )
                }
            }

            if (showPrism) {
                Box(Modifier.width(prismWidth).height(78.dp), contentAlignment = Alignment.Center) {
                    // Полупрозрачная тень выходит за границы иллюстрации, не увеличивая шапку.
                    Image(
                        painterResource(if (dark) UiR.drawable.pp_ui_send_prism_mint else UiR.drawable.pp_ui_send_prism_blue),
                        contentDescription = null,
                        modifier = Modifier.requiredSize(prismWidth * (300f / 233f)),
                    )
                }
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = if (hasAssets) (-12).dp else (-2).dp),
        ) {
            Icon(
                painterResource(UiR.drawable.pp_ui_close),
                contentDescription = stringResource(UiR.string.ui_action_close),
                tint = Color.White,
                modifier = Modifier
                    .size(32.dp)
                    .background(Color.White.copy(alpha = 0.12f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(6.dp),
            )
        }
    }
}

@Composable
private fun EmptyAssets() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.home_empty_assets),
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .background(Color.White.copy(alpha = 0.13f), RoundedCornerShape(20.dp))
                .padding(14.dp),
            tint = Color.White,
        )
        Text(
            text = stringResource(R.string.home_empty_assets),
            modifier = Modifier.padding(top = 15.dp),
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.home_empty_assets_hint),
            modifier = Modifier.width(230.dp).padding(top = 6.dp),
            color = Color.White.copy(alpha = 0.86f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}
