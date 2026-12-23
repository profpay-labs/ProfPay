package com.profpay.core.common.ext

import android.annotation.SuppressLint
import android.content.SharedPreferences

/** Возвращает результат синхронной записи, который KTX edit не передаёт вызывающему коду. */
@SuppressLint("UseKtx")
inline fun SharedPreferences.editAndCommit(action: SharedPreferences.Editor.() -> Unit): Boolean {
    val editor = edit()
    editor.action()

    return editor.commit()
}
