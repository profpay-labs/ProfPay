package com.profpay.feature.wallet.presentation.systemtrx

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.walletBackdrop

@Preview(name = "Системный TRX · светлая", widthDp = 390, heightDp = 780)
@Preview(name = "Системный TRX · тёмная", widthDp = 390, heightDp = 780, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun SystemTrxAvailablePreview() {
    SystemTrxPreview(SystemTrxBackupMode.Available)
}

@Preview(name = "Создание или восстановление адреса", widthDp = 360, heightDp = 720)
@Composable
private fun SystemTrxMissingPreview() {
    SystemTrxPreview(SystemTrxBackupMode.Missing)
}

@Preview(name = "Ключ недоступен", widthDp = 360, heightDp = 720)
@Composable
private fun SystemTrxKeyUnavailablePreview() {
    SystemTrxPreview(SystemTrxBackupMode.KeyUnavailable)
}

@Preview(name = "Загрузка Системного TRX", widthDp = 360, heightDp = 720)
@Composable
private fun SystemTrxLoadingPreview() {
    SystemTrxPreview(mode = null)
}

@Composable
private fun SystemTrxPreview(mode: SystemTrxBackupMode?) {
    val hasAddress = mode == SystemTrxBackupMode.Available || mode == SystemTrxBackupMode.KeyUnavailable

    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        val colors = MaterialTheme.colorScheme

        SystemTrxScreen(
            address = if (hasAddress) "TExampleReserve0000000000000000000" else "",
            balanceSun = if (hasAddress) 24_006_486.toBigInteger() else null,
            bottomPadding = 0.dp,
            backupMode = mode,
            onCopy = {},
            onShare = {},
            onHistory = {},
            onReissue = if (mode == SystemTrxBackupMode.Available) ({}) else null,
            onSaveBackup = {},
            onOpenBackup = {},
            onCreate = {},
            modifier = Modifier.fillMaxSize().walletBackdrop(),
            header = { actions ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 21.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.system_trx_title),
                        modifier = Modifier.weight(1f),
                        color = if (colors.isGraphite) colors.onBackground else Color.White,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    actions()
                }
            },
        )
    }
}
