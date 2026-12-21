package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar

@Composable
internal fun WalletItemStatus(
    title: String,
    unavailableMessage: String,
    loading: Boolean,
    onBack: () -> Unit,
) {
    CustomScaffoldWallet {
        CustomTopAppBar(title = title, goToBack = onBack)

        CustomBottomCard(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator()
                } else {
                    Text(
                        text = unavailableMessage,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
