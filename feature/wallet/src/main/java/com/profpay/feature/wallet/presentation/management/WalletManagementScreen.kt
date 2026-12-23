package com.profpay.feature.wallet.presentation.management

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.feature.wallet.presentation.management.components.AddWalletSheet
import com.profpay.feature.wallet.presentation.management.components.WalletCards
import com.profpay.feature.wallet.presentation.management.components.WalletControlSheet
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import kotlinx.coroutines.launch

@Composable
fun <SeedAccess : Any> WalletManagementScreen(
    wallets: List<WalletProfileSummary>,
    currentId: Long,
    bottomPadding: Dp,
    onCreate: () -> Unit,
    onRecover: () -> Unit,
    onSelect: suspend (Long) -> Unit,
    onRename: suspend (Long, String) -> Unit,
    onDelete: suspend (Long) -> Unit,
    seedAccessForWallet: (Long) -> SeedAccess?,
    allowsSeed: (SeedAccess) -> Boolean,
    loadSeed: suspend (SeedAccess) -> String?,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var menuId by remember { mutableStateOf<Long?>(null) }
    var adding by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun perform(action: suspend () -> Unit) {
        if (busy) return

        busy = true
        menuId = null
        scope.launch {
            try {
                action()
            } finally {
                busy = false
            }
        }
    }

    fun open(id: Long) = perform { onSelect(id) }

    Column(modifier) {
        header()

        CustomBottomCard {
            WalletCards(
                wallets = wallets,
                currentId = currentId,
                enabled = !busy,
                bottomPadding = bottomPadding,
                onSelect = ::open,
                onMenu = { menuId = it },
                onAdd = { adding = true },
            )
        }
    }

    if (adding) {
        AddWalletSheet(
            onDismiss = { adding = false },
            onCreate = onCreate,
            onRecover = onRecover,
        )
    }

    val wallet = wallets.firstOrNull { it.id == menuId } ?: return
    val seedAccess = if (wallet.id == currentId) seedAccessForWallet(wallet.id) else null

    WalletControlSheet(
        wallet = wallet,
        onDismiss = { menuId = null },
        onSelect = { open(wallet.id) },
        onRename = { name -> perform { onRename(wallet.id, name) } },
        onDelete = { perform { onDelete(wallet.id) } },
        seedAccess = seedAccess,
        allowsSeed = allowsSeed,
        loadSeed = loadSeed,
    )
}
