package com.profpay.wallet.presentation.ui.components.custom

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// У прокручиваемых экранов этот отступ идёт после контента, чтобы список проходил под панелью.
val LocalBottomPadding = compositionLocalOf { 0f }

@Composable
fun getBottomPadding(): Float = LocalBottomPadding.current

// Общие экраны создания кошелька открываются и при первом запуске, и поверх вкладок.
@Composable
fun Modifier.walletNavigationPadding(): Modifier =
    windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = getBottomPadding().dp)))
