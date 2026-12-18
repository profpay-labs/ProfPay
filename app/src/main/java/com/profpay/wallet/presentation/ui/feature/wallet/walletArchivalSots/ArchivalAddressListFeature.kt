package com.profpay.wallet.presentation.ui.feature.wallet.walletArchivalSots

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding

@Composable
fun ArchivalAddressListFeature(
    addresses: List<AddressWithTokensLocal>,
    goToWalletAddress: () -> Unit,
) {
    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 12.dp + getBottomPadding().dp),
    ) {
        items(addresses) { addressWithTokens ->
            CardArchivalAddressFeature(
                goToWalletAddress = goToWalletAddress,
                addressWithTokens = addressWithTokens,
            )
        }
    }
}
