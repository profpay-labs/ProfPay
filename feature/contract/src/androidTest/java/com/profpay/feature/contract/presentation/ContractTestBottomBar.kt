package com.profpay.feature.contract.presentation

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal const val ContractTestBottomBarLabel = "Нижняя навигация"

@Composable
internal fun ContractTestBottomBar() {
    Spacer(
        Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .height(81.dp)
            .semantics { contentDescription = ContractTestBottomBarLabel },
    )
}
