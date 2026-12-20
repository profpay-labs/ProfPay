package com.profpay.data.user.repository

internal fun deviceDisplayName(manufacturer: String?, model: String?): String? {
    fun clean(value: String?) = value?.trim()?.takeUnless {
        it.isBlank() || it.equals("unknown", ignoreCase = true)
    }

    val device = clean(model) ?: return clean(manufacturer)?.take(80)
    val maker = clean(manufacturer)
    val name = if (maker == null || device.startsWith(maker, ignoreCase = true)) {
        device
    } else {
        maker.replaceFirstChar(Char::titlecase) + " " + device
    }

    return name.take(80)
}
