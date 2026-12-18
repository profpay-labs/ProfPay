package com.profpay.wallet.presentation.ui.screens

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar

@RequiresApi(Build.VERSION_CODES.S)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FAQScreen(
    goToAboutUs: () -> Unit,
    goToSecurity: () -> Unit,
) {
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartInDevelopment() {
    CustomScaffoldWallet { bottomPadding ->
        CustomTopAppBar("Смарт-контракты")

        CustomBottomCard(
            bottomPadding = bottomPadding,
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(R.drawable.pp_smart), null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Раздел в разработке", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}
