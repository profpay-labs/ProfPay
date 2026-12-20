package com.profpay.wallet.presentation.ui.shared

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.R

@Composable
fun sharedPref(): SharedPreferences =
    LocalContext.current.getSharedPreferences(
        WalletSpace.current.storageName(ContextCompat.getString(LocalContext.current, R.string.preference_file_key)),
        Context.MODE_PRIVATE,
    )
