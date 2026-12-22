package com.profpay.wallet.security

import android.app.NotificationManager
import android.content.Context
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.workers.AutomaticAmlHistory
import java.io.File

object EmergencyPrivacy {
    private fun marker(context: Context) = File(context.noBackupFilesDir, "private_login")

    fun active(context: Context): Boolean = WalletSpace.current == WalletSpace.Secondary || marker(context).exists()

    @Synchronized
    fun suppress(context: Context) {
        val flag = marker(context)
        check(flag.createNewFile() || flag.isFile)
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }

    @Synchronized
    fun resume(context: Context) {
        val flag = marker(context)
        if (!flag.exists()) return

        AutomaticAmlHistory.resetSince(context)
        check(flag.delete())
    }
}
