package com.profpay.core.security.privacy

import android.content.Context
import com.profpay.core.common.WalletSpace
import java.io.File

object EmergencyPrivacy {
    fun active(context: Context): Boolean = WalletSpace.current == WalletSpace.Secondary || hasMarker(context)

    fun hasMarker(context: Context): Boolean = marker(context).exists()

    fun mark(context: Context) {
        val flag = marker(context)
        check(flag.createNewFile() || flag.isFile)
    }

    fun clearMarker(context: Context) {
        check(marker(context).delete())
    }

    private fun marker(context: Context) = File(context.noBackupFilesDir, "private_login")
}
