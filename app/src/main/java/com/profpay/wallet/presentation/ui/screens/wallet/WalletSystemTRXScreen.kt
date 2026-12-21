package com.profpay.wallet.presentation.ui.screens.wallet

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.walletSystemTRX.BackupMode
import com.profpay.wallet.presentation.ui.feature.wallet.walletSystemTRX.SystemTrxBackup
import com.profpay.wallet.presentation.ui.feature.wallet.walletSystemTRX.SystemTrxContent
import com.profpay.wallet.presentation.viewmodel.wallet.ReissueCentralAddressViewModel
import com.profpay.wallet.presentation.viewmodel.wallet.ReserveBackupWalletChanged
import com.profpay.wallet.presentation.viewmodel.wallet.ReserveDocument
import com.profpay.wallet.presentation.viewmodel.wallet.WalletSystemTRXScreenViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun WalletSystemTRXScreen(
    goToBack: () -> Unit,
    goToCentralAddressTxHistory: () -> Unit,
    viewModel: WalletSystemTRXScreenViewModel = hiltViewModel(),
    reissueViewModel: ReissueCentralAddressViewModel = hiltViewModel(),
) {
    val connection = LocalConnection.current
    val reserve by viewModel.reserve.collectAsStateWithLifecycle()
    val account = reserve?.account
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = rememberWalletMessages()

    var busy by remember { mutableStateOf(false) }

    fun perform(success: String, action: suspend () -> Unit) {
        if (busy) return

        busy = true

        scope.launch {
            try {
                action()
                messages.success(success)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: ReserveBackupWalletChanged) {
                messages.signal("Кошелёк изменился", "Выберите нужный кошелёк и откройте выбор файла заново.")
            } catch (_: Exception) {
                messages.signal(
                    "Не удалось завершить действие",
                    "Проверьте доступ к файлу и выбранный кошелёк. Другой системный адрес заменить нельзя.",
                )
            } finally {
                busy = false
            }
        }
    }

    fun pickDocument(kind: ReserveDocument, launch: () -> Unit) {
        try {
            if (!viewModel.launchDocumentPicker(kind, launch)) {
                messages.signal("Кошелёк не выбран", "Выберите кошелёк для резервной копии Системного TRX.")
            }
        } catch (_: ActivityNotFoundException) {
            messages.signal("Файлы недоступны", "Не удалось открыть системный выбор файла.")
        } catch (_: SecurityException) {
            messages.signal("Нет доступа к файлам", "Система запретила открытие проводника.")
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val walletId = viewModel.documentReturned(ReserveDocument.Save)

        if (uri != null) {
            perform("Копия сохранена и проверена") {
                viewModel.saveBackup(context.contentResolver, uri, walletId)
            }
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val walletId = viewModel.documentReturned(ReserveDocument.Restore)

        if (uri != null) {
            val success = if (account?.keyAvailable == true) "Копия проверена" else "Системный TRX восстановлен"
            perform(success) {
                viewModel.restoreBackup(context.contentResolver, uri, walletId)
            }
        }
    }

    val backupMode = when {
        reserve == null -> null
        account?.keyAvailable == true -> BackupMode.Available
        account != null -> BackupMode.KeyUnavailable
        else -> BackupMode.Missing
    }

    SystemTrxContent(
        address = account?.address.orEmpty(),
        balanceSun = account?.trxBalance,
        messages = messages,
        backupActions = backupMode?.let { mode ->
            @Composable {
                SystemTrxBackup(
                    mode = mode,
                    enabled = !busy,
                    onSave = { pickDocument(ReserveDocument.Save) { save.launch("ProfPay-TRX.pptrx") } },
                    onOpen = { pickDocument(ReserveDocument.Restore) { open.launch(arrayOf("*/*")) } },
                    onCreate = { perform("Адрес создан") { viewModel.createReserve() } },
                )
            }
        },
        onBack = goToBack,
        onHistory = goToCentralAddressTxHistory,
        canReissue = account?.keyAvailable == true,
        onReissue = { connection.whenOnline { reissueViewModel.reissueCentralAddress() } },
        onCopy = { address ->
            scope.launch {
                val clip = ClipData.newPlainText("Wallet address", address)
                messages.copy(clipboard, clip, "Адрес скопирован")
            }
        },
        onShare = { address ->
            try {
                context.startActivity(Intent.createChooser(receiveShareIntent(address, "TRX"), "Поделиться адресом"))
            } catch (_: ActivityNotFoundException) {
                messages.signal("Не удалось поделиться", "Скопируйте адрес вручную.")
            }
        },
    )
}
