package com.profpay.domain.wallet.exception

import java.io.IOException

class WalletStorageFailure(cause: Throwable) : IOException("Wallet storage operation failed", cause)
