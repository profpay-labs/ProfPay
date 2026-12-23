package com.profpay.core.security.lock

import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.domain.wallet.ActiveWalletManager.Selection

data class WalletSession(val wallet: Selection, val unlock: UnlockedSession)
