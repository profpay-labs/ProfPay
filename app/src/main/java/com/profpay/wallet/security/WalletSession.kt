package com.profpay.wallet.security

import com.profpay.core.security.lock.AppLockManager.UnlockedSession
import com.profpay.domain.wallet.ActiveWalletManager.Selection

internal data class WalletSession(val wallet: Selection, val unlock: UnlockedSession)
