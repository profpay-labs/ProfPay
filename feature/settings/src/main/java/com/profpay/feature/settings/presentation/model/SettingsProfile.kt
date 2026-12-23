package com.profpay.feature.settings.presentation.model

data class SettingsProfile(
    val userId: Long,
    val appId: String,
    val telegramId: Long?,
    val username: String?,
) {
    val linked: Boolean get() = telegramId != null && telegramId > 0

    val handle: String?
        get() = username?.trim()?.trimStart('@')
            ?.takeIf { linked && it.isNotBlank() }
            ?.let { "@$it" }
}

sealed interface ProfileState {
    data object Loading : ProfileState
    data object Unavailable : ProfileState
    data class Ready(val profile: SettingsProfile) : ProfileState
}
