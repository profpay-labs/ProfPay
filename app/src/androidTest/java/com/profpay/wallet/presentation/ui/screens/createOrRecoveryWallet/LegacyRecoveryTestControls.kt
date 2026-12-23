package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.theme.walletBackdrop

@Composable
fun TitleCreateOrRecoveryWalletFeature(
    title: String,
    bottomContent: (@Composable () -> Unit)? = null,
    goToBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().walletBackdrop(184.dp).imePadding()) {
        CustomTopAppBar(title = title, goToBack = goToBack)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (bottomContent == null) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .walletNavigationPadding()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                ) {
                    content()
                }
                return@Surface
            }

            Column(
                modifier = Modifier.walletNavigationPadding().padding(horizontal = 16.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.fillMaxWidth().weight(1f)) {
                    content()
                }
                bottomContent()
            }
        }
    }
}

@Composable
fun BottomButtonsForCoRFeature(
    goToBack: () -> Unit,
    goToNext: () -> Unit,
    allowGoToNext: Boolean,
    currentScreen: Int,
    quantityScreens: Int,
) {
    val colors = MaterialTheme.colorScheme
    val colorGoToNext = if (allowGoToNext) colors.onPrimary else colors.outline

    Row(modifier = Modifier.fillMaxWidth(0.9f), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(0.33f), contentAlignment = Alignment.CenterStart) {
            IconButton(
                onClick = { goToBack() },
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .size(width = 72.dp, height = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Назад",
                    tint = colors.primary,
                )
            }
        }
        Row(
            modifier = Modifier.weight(0.33f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            for (i in 1..quantityScreens) {
                val color =
                    if (i == currentScreen) {
                        colors.primary
                    } else {
                        colors.outlineVariant
                    }
                Box(
                    modifier =
                        Modifier
                            .padding(horizontal = 4.dp)
                            .clip(CircleShape)
                            .background(color)
                            .size(10.dp),
                )
            }
        }
        Box(modifier = Modifier.weight(0.33f), contentAlignment = Alignment.CenterEnd) {
            IconButton(
                onClick = goToNext,
                enabled = allowGoToNext,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (allowGoToNext) colors.primary else colors.surface)
                        .size(width = 72.dp, height = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Далее",
                    tint = colorGoToNext,
                )
            }
        }
    }
}
