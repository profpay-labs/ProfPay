package com.profpay.wallet.presentation.ui.screens.wallet

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.domain.wallet.exception.WalletSelectionUnavailable
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.feature.wallet.walletSystem.AddWalletSheet
import com.profpay.wallet.presentation.ui.feature.wallet.walletSystem.WalletCards
import com.profpay.wallet.presentation.ui.feature.wallet.walletSystem.WalletControlSheet
import com.profpay.wallet.presentation.viewmodel.wallet.WalletSystemViewModel
import com.profpay.wallet.wallet.RevealWalletSeed
import kotlinx.coroutines.launch
import java.io.IOException

@Composable
fun WalletSystemScreen(
    goToBack: () -> Unit,
    goToWalletInfo: () -> Unit,
    onCreate: () -> Unit,
    onRecover: () -> Unit,
    viewModel: WalletSystemViewModel = hiltViewModel(),
) {
    val wallets by viewModel.walletList.collectAsStateWithLifecycle()
    val currentId by viewModel.currentWalletId.collectAsStateWithLifecycle()
    val seedAccess by viewModel.seedReveal.access.collectAsStateWithLifecycle(initialValue = null)

    WalletSystemContent(
        wallets = wallets,
        currentId = currentId,
        onBack = goToBack,
        onCreate = onCreate,
        onRecover = onRecover,
        onSelected = goToWalletInfo,
        select = viewModel::selectWallet,
        rename = viewModel::renameWallet,
        delete = viewModel::deleteWallet,
        seedAccess = seedAccess,
        allowsSeed = viewModel.seedReveal::allows,
        loadSeed = viewModel.seedReveal::invoke,
    )
}

@Composable
internal fun WalletSystemContent(
    wallets: List<WalletProfileSummary>,
    currentId: Long,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onRecover: () -> Unit,
    onSelected: () -> Unit,
    select: suspend (Long) -> Unit,
    rename: suspend (Long, String) -> Unit,
    delete: suspend (Long) -> Unit,
    seedAccess: RevealWalletSeed.Access?,
    allowsSeed: (RevealWalletSeed.Access) -> Boolean,
    loadSeed: suspend (RevealWalletSeed.Access) -> String?,
) {
    val messages = rememberWalletMessages()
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
            } catch (_: SQLiteException) {
                messages.critical("Ошибка базы данных", "Не удалось изменить кошелёк.")
            } catch (_: WalletSelectionUnavailable) {
                messages.critical("Кошелёк недоступен", "Выберите другой кошелёк из списка.")
            } catch (_: IOException) {
                messages.critical("Ошибка записи", "Не удалось сохранить выбор кошелька.")
            } finally {
                busy = false
            }
        }
    }

    fun open(id: Long) = perform {
        select(id)
        onSelected()
    }

    CustomScaffoldWallet(messages = messages) {
        CustomTopAppBar(title = "Кошельки", goToBack = onBack)

        CustomBottomCard {
            WalletCards(
                wallets = wallets,
                currentId = currentId,
                enabled = !busy,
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
    WalletControlSheet(
        wallet = wallet,
        onDismiss = { menuId = null },
        onSelect = { open(wallet.id) },
        onRename = { name -> perform { rename(wallet.id, name) } },
        onDelete = { perform { delete(wallet.id) } },
        seedAccess = seedAccess?.takeIf { it.walletId == wallet.id && wallet.id == currentId },
        allowsSeed = allowsSeed,
        loadSeed = loadSeed,
    )
}
