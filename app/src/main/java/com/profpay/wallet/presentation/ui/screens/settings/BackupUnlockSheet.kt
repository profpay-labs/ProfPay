package com.profpay.wallet.presentation.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.launch

internal enum class UnlockHelp(
    @param:DrawableRes val icon: Int,
    val title: String,
    val description: String,
) {
    Password(
        R.drawable.pp_security_emergency,
        "Какой пароль нужен?",
        "Введите пароль, который вы задали при сохранении файла .ppwallet. PIN-код приложения для этого не используется.",
    ),
    Forgotten(
        R.drawable.pp_key,
        "Забыли пароль?",
        "ProfPay не может сбросить пароль или открыть эту копию без него.",
    ),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupUnlockSheet(help: UnlockHelp, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun close() {
        scope.launch {
            sheet.hide()
            if (!sheet.isVisible) onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = colors.surface,
        tonalElevation = 0.dp,
        scrimColor = if (colors.isGraphite) Color(0x9C02070A) else Color(0x50081A3A),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = null,
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(
                Modifier
                    .padding(bottom = 15.dp)
                    .size(34.dp, 4.dp)
                    .background(colors.outlineVariant, RoundedCornerShape(4.dp)),
            )
            BackupRowIcon(help.icon)
            Text(
                text = help.title,
                modifier = Modifier.padding(top = 13.dp).semantics { heading() },
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = help.description,
                modifier = Modifier.padding(top = 8.dp, bottom = 15.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.detail,
                textAlign = TextAlign.Center,
            )

            when (help) {
                UnlockHelp.Password -> {
                    HelpRow(R.drawable.pp_settings_file, "Проверьте файл", "Для каждой копии вы могли задать свой пароль.")
                    HorizontalDivider(Modifier.padding(start = 48.dp), color = colors.outlineVariant)
                    HelpRow(
                        R.drawable.pp_wallet,
                        "Выберите кошельки",
                        "После открытия файла вы увидите состав копии. Восстановление нужно будет подтвердить.",
                    )
                }

                UnlockHelp.Forgotten -> {
                    HelpRow(
                        R.drawable.pp_settings_phone,
                        "Есть доступ на другом устройстве",
                        "Создайте на нём новую копию и задайте другой пароль.",
                    )
                    HorizontalDivider(Modifier.padding(start = 48.dp), color = colors.outlineVariant)
                    HelpRow(
                        R.drawable.pp_seed_phrase,
                        "Есть seed-фраза",
                        "Вернитесь к выбору способа восстановления и выберите «Ввести seed-фразу».",
                    )
                }
            }

            Spacer(Modifier.size(20.dp))
            BackupPrimaryAction("Понятно", enabled = true, onClick = ::close)
        }
    }
}

@Composable
private fun HelpRow(@DrawableRes icon: Int, title: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
            BackupRowLabel(icon, title, detail)
        }
    }
}
