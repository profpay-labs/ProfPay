package com.profpay.wallet.presentation.ui.feature.wallet.walletSystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressSheet
import com.profpay.wallet.wallet.RevealWalletSeed

private enum class WalletPage { Actions, Manage, Rename, Seed, Delete }

@Composable
internal fun WalletControlSheet(
    wallet: WalletProfileSummary,
    onDismiss: () -> Unit,
    onSelect: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    seedAccess: RevealWalletSeed.Access?,
    allowsSeed: (RevealWalletSeed.Access) -> Boolean,
    loadSeed: suspend (RevealWalletSeed.Access) -> String?,
) {
    var page by remember(wallet.id) { mutableStateOf(WalletPage.Actions) }
    var requestedAccess by remember(wallet.id) { mutableStateOf<RevealWalletSeed.Access?>(null) }
    val reveal = requestedAccess?.takeIf { it == seedAccess && allowsSeed(it) }
    val visiblePage = if (reveal != null) WalletPage.Seed else page
    val title = when (visiblePage) {
        WalletPage.Actions, WalletPage.Manage -> wallet.name
        WalletPage.Rename -> "Название кошелька"
        WalletPage.Seed -> "Сид-фраза"
        WalletPage.Delete -> "Удалить кошелёк?"
    }

    LaunchedEffect(seedAccess) {
        if (requestedAccess != seedAccess) requestedAccess = null
    }

    // Защищённое окно создаётся до загрузки слов и уничтожается при выходе.
    key(wallet.id, reveal) {
        AddressSheet(
            title = title,
            onDismiss = onDismiss,
            securePolicy = if (reveal != null) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
        ) {
            when (visiblePage) {
                WalletPage.Actions -> WalletOptions {
                    WalletAction("Перейти", R.drawable.pp_forward, onClick = onSelect)
                    OptionDivider()
                    WalletAction("Управлять", R.drawable.pp_nav_settings) { page = WalletPage.Manage }
                }

                WalletPage.Manage -> WalletOptions {
                    WalletAction("Переименовать", R.drawable.pp_edit) { page = WalletPage.Rename }
                    OptionDivider()
                    WalletAction(
                        title = "Посмотреть сид-фразу",
                        icon = R.drawable.pp_key,
                        enabled = seedAccess != null,
                    ) {
                        if (seedAccess != null && allowsSeed(seedAccess)) requestedAccess = seedAccess
                    }
                    OptionDivider()
                    WalletAction("Удалить кошелёк", R.drawable.pp_delete, destructive = true) {
                        page = WalletPage.Delete
                    }
                }

                WalletPage.Rename -> RenameWallet(wallet.name, onRename)
                WalletPage.Seed -> if (reveal != null) {
                    WalletSeed(
                        loadSeed = { loadSeed(reveal) },
                        allowsSeed = { allowsSeed(reveal) },
                        onHide = { requestedAccess = null },
                    )
                }
                WalletPage.Delete -> ConfirmWalletDeletion(wallet, onDelete) { page = WalletPage.Manage }
            }
        }
    }
}

@Composable
internal fun AddWalletSheet(onDismiss: () -> Unit, onCreate: () -> Unit, onRecover: () -> Unit) {
    AddressSheet("Добавить кошелёк", onDismiss) {
        WalletOptions {
            WalletAction("Создать новый кошелёк", R.drawable.pp_plus) {
                onDismiss()
                onCreate()
            }

            OptionDivider()

            WalletAction("Восстановить кошелёк", R.drawable.pp_refresh) {
                onDismiss()
                onRecover()
            }
        }
    }
}

@Composable
private fun WalletOptions(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)
            .clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 3.dp),
    ) {
        content()
    }
}

@Composable
private fun OptionDivider() {
    HorizontalDivider(
        Modifier.padding(start = 70.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f),
    )
}

@Composable
private fun WalletAction(
    title: String,
    @DrawableRes icon: Int,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (destructive) colors.error else colors.primary

    Row(
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).background(
                color = if (destructive) tint.copy(alpha = 0.12f) else colors.primaryContainer,
                shape = RoundedCornerShape(14.dp),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(21.dp), tint = tint)
        }

        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = if (destructive) tint else colors.onSurface,
        )

        Icon(painterResource(R.drawable.pp_right), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun ConfirmWalletDeletion(wallet: WalletProfileSummary, onDelete: () -> Unit, onCancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(16.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(wallet.name, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)

            val address = wallet.generalAddress
            if (!address.isNullOrBlank()) {
                Text(address, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }

        Text(
            text = "Кошелёк будет удалён с устройства. История операций сохранится. " +
                "Для восстановления доступа понадобится сид-фраза. Убедитесь, что сохранили её.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
        )

        Button(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
        ) {
            Text("Подтвердить удаление")
        }

        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
            Text("Назад")
        }
    }
}
