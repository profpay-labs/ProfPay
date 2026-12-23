package com.profpay.feature.wallet.presentation.management

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.walletBackdrop

@Preview(name = "Кошельки · светлая", widthDp = 390, heightDp = 780)
@Preview(name = "Кошельки · тёмная", widthDp = 390, heightDp = 780, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WalletManagementWithProfilesPreview() {
    WalletManagementPreview(
        listOf(
            WalletProfileSummary(1, "Основной", "TExampleWallet00000000000000000001"),
            WalletProfileSummary(2, "Резервный", "TExampleWallet00000000000000000002"),
        ),
    )
}

@Preview(name = "Кошельки · пустой список", widthDp = 360, heightDp = 720)
@Composable
private fun WalletManagementEmptyPreview() {
    WalletManagementPreview(emptyList())
}

@Composable
private fun WalletManagementPreview(wallets: List<WalletProfileSummary>) {
    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        val colors = MaterialTheme.colorScheme

        WalletManagementScreen<Unit>(
            wallets = wallets,
            currentId = 1,
            bottomPadding = 0.dp,
            onCreate = {},
            onRecover = {},
            onSelect = {},
            onRename = { _, _ -> },
            onDelete = {},
            seedAccessForWallet = { null },
            allowsSeed = { false },
            loadSeed = { null },
            modifier = Modifier.fillMaxSize().walletBackdrop(),
            header = {
                Text(
                    text = stringResource(R.string.wallet_management_title),
                    modifier = Modifier.padding(horizontal = 21.dp, vertical = 23.dp),
                    color = if (colors.isGraphite) colors.onBackground else Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            },
        )
    }
}
