package com.profpay.core.common

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.UUID

// Процесс выбирается Android по записи Activity в манифесте. Параметры Intent не меняют хранилище.
enum class WalletSpace {
    Primary,
    Secondary;

    fun storageName(original: String): String = when (this) {
        Primary -> original
        Secondary -> "secondary_$original"
    }

    fun installationId(saved: String?): String {
        val prefix = when (this) {
            Primary -> ""
            Secondary -> "local:"
        }
        val id = saved ?: "$prefix${UUID.randomUUID()}"
        check(id.startsWith("local:") == (this == Secondary) && !id.startsWith("profile:"))

        return id
    }

    companion object {
        val current: WalletSpace
            get() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    return fromProcessName(Application.getProcessName())
                }

                error("A Context is required to resolve the wallet process before Android 9")
            }

        fun fromContext(context: Context): WalletSpace {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return current

            val pid = Process.myPid()
            val manager = context.getSystemService(ActivityManager::class.java)
            val processName = manager?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
            check(!processName.isNullOrBlank()) { "Could not identify the wallet process" }

            return fromProcessName(processName)
        }

        private fun fromProcessName(name: String): WalletSpace = when {
            name.endsWith(":secondary") -> Secondary
            else -> Primary
        }
    }
}
