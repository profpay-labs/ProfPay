package com.profpay.feature.onboarding.presentation.seed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.theme.walletBackdrop

enum class SeedDraftStatus { Loading, Expired, Failed }

@Composable
fun SeedDraftPlaceholder(status: SeedDraftStatus, goToBack: () -> Unit) {
    when (status) {
        SeedDraftStatus.Loading -> Box(
            Modifier.fillMaxSize().walletBackdrop(184.dp).walletNavigationPadding(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }

        SeedDraftStatus.Expired -> {
            Box(Modifier.fillMaxSize().walletBackdrop(184.dp))
            PrismError(
                title = "Создание прервано",
                message = "Приложение было перезапущено. Если вы сохранили слова, " +
                    "выберите «Восстановить кошелёк» и введите их.",
                actionLabel = "К выбору кошелька",
                onAction = goToBack,
                onDismiss = goToBack,
            )
        }

        SeedDraftStatus.Failed -> {
            Box(Modifier.fillMaxSize().walletBackdrop(184.dp))
            PrismError(
                title = "Не удалось создать кошелёк",
                message = "Вернитесь назад и попробуйте ещё раз.",
                actionLabel = "Назад",
                onAction = goToBack,
                onDismiss = goToBack,
            )
        }
    }
}
