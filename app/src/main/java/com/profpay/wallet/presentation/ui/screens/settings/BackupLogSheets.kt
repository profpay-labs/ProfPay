package com.profpay.wallet.presentation.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.domain.user.model.BackupLogin
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceSheetIcon

internal sealed interface BackupLogSheet {
    data class Entry(
        val login: BackupLogin,
    ) : BackupLogSheet

    data object Protection : BackupLogSheet

    data object Unrecognized : BackupLogSheet
}

@Composable
internal fun BackupLogHelpSheet(onDismiss: () -> Unit, onMore: () -> Unit) {
    LogSheet("Какие входы здесь видны?", R.drawable.pp_clock, onDismiss) {
        Explanation(
            "Журнал показывает до 100 последних входов в ProfPay по файлу .ppwallet. " +
                "Обычная разблокировка по PIN-коду сюда не попадает.",
        )
        Explanation("Нажмите на запись, чтобы посмотреть время входа, устройство, IP-адрес и номер копии.")

        TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text("О резервных копиях") }
    }
}

@Composable
internal fun BackupLogDetails(sheet: BackupLogSheet, onDismiss: () -> Unit, onUnrecognized: () -> Unit) {
    when (sheet) {
        is BackupLogSheet.Entry -> LogSheet(sheet.login.deviceName, R.drawable.pp_settings_phone, onDismiss) {
            LoginDetails(sheet.login)
            TextButton(onClick = onUnrecognized, modifier = Modifier.fillMaxWidth()) { Text("Не узнаёте вход?") }
        }

        BackupLogSheet.Protection -> LogSheet("Как защитить копию", R.drawable.pp_security_emergency, onDismiss) {
            Explanation("Храните пароль отдельно от файла .ppwallet. Вместе они дают доступ к деньгам.")
            Explanation("Не отправляйте файл и пароль другим людям, даже если они представляются поддержкой ProfPay.")
        }

        BackupLogSheet.Unrecognized -> LogSheet("Не узнаёте вход?", R.drawable.pp_security_emergency, onDismiss) {
            Explanation(
                "В «Истории копий» найдите файл по номеру и отзовите доступ. " +
                    "Это запретит новые входы в ProfPay по этой копии.",
            )
            Explanation(
                "Ключи внутри файла останутся действительными. " +
                    "Если файл и пароль попали в чужие руки, переведите средства на новый кошелёк.",
            )
        }
    }
}

@Composable
private fun LogSheet(
    title: String,
    @DrawableRes icon: Int,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DeviceAccessSheet(
        title = title,
        titleAlign = TextAlign.Center,
        onDismiss = onDismiss,
        illustration = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DeviceSheetIcon(icon)
            }
        },
    ) {
        content()
        BackupPrimaryAction("Понятно", enabled = true, onClick = onDismiss)
    }
}

@Composable
private fun Explanation(message: String) {
    Text(
        message,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun LoginDetails(login: BackupLogin) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(17.dp))
            .padding(horizontal = 13.dp, vertical = 4.dp),
    ) {
        LoginFact(R.drawable.pp_clock, "Дата и время", login.at.localTime(), compact = false)
        HorizontalDivider(Modifier.padding(start = 27.dp))
        LoginFact(R.drawable.pp_signin_globe, "IP-адрес", login.ipAddress ?: "Нет данных", compact = false)
        HorizontalDivider(Modifier.padding(start = 27.dp))
        LoginFact(R.drawable.pp_settings_file, "Копия", login.id.take(8), compact = false)
    }
}
