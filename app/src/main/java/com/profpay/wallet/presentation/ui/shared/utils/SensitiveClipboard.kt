package com.profpay.wallet.presentation.ui.shared.utils

import android.content.ClipData
import android.os.PersistableBundle

// Системный ключ скрывает содержимое в превью Android 13 и не требует класса API 33.
private const val SENSITIVE_CLIP_KEY = "android.content.extra.IS_SENSITIVE"

internal fun sensitiveTextClip(text: String): ClipData {
    val clip = ClipData.newPlainText("", text)
    clip.description.extras = PersistableBundle().apply {
        putBoolean(SENSITIVE_CLIP_KEY, true)
    }

    return clip
}
