package com.profpay.feature.wallet.presentation.management

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.wallet.exception.WalletSelectionUnavailable
import com.profpay.domain.wallet.exception.WalletStorageFailure
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import java.io.IOException

@Composable
fun WalletManagementRoute(
    onBack: () -> Unit,
    onSelected: () -> Unit,
    onCreate: () -> Unit,
    onRecover: () -> Unit,
    viewModel: WalletSystemViewModel = hiltViewModel(),
) {
    val wallets by viewModel.walletList.collectAsStateWithLifecycle()
    val currentId by viewModel.currentWalletId.collectAsStateWithLifecycle()
    val seedAccess by viewModel.seedAccess.collectAsStateWithLifecycle(initialValue = null)
    val resources = LocalContext.current.resources
    val messages = rememberWalletMessages()

    suspend fun changeWallet(action: suspend () -> Unit) {
        try {
            action()
        } catch (_: WalletStorageFailure) {
            messages.critical(
                resources.getString(R.string.wallet_management_database_error),
                resources.getString(R.string.wallet_management_database_message),
            )
        } catch (_: WalletSelectionUnavailable) {
            messages.critical(
                resources.getString(R.string.wallet_management_unavailable),
                resources.getString(R.string.wallet_management_choose_another),
            )
        } catch (_: IOException) {
            messages.critical(
                resources.getString(R.string.wallet_management_write_error),
                resources.getString(R.string.wallet_management_write_message),
            )
        }
    }

    CustomScaffoldWallet(messages = messages) { bottomPadding ->
        WalletManagementScreen(
            wallets = wallets,
            currentId = currentId,
            bottomPadding = bottomPadding.dp,
            onCreate = onCreate,
            onRecover = onRecover,
            onSelect = { id ->
                changeWallet {
                    viewModel.selectWallet(id)
                    onSelected()
                }
            },
            onRename = { id, name -> changeWallet { viewModel.renameWallet(id, name) } },
            onDelete = { id -> changeWallet { viewModel.deleteWallet(id) } },
            seedAccessForWallet = { id -> seedAccess?.takeIf { it.walletId == id } },
            allowsSeed = viewModel::allowsSeed,
            loadSeed = viewModel::revealSeed,
            header = {
                CustomTopAppBar(
                    title = stringResource(R.string.wallet_management_title),
                    goToBack = onBack,
                )
            },
        )
    }
}
