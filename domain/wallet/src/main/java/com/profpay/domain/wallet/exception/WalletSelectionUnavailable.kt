package com.profpay.domain.wallet.exception

import java.io.IOException

class WalletSelectionUnavailable : IOException("The selected wallet is no longer available")
