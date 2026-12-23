package com.profpay.feature.settings.presentation.security.devices.components

import androidx.compose.runtime.key
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.domain.user.model.LoginAlert
import com.profpay.domain.user.model.PendingProfileDevice

internal val LinkedDevice.key get() = "device:" + (id ?: "$linkedAt:$model")
internal val PendingProfileDevice.key get() = "request:$id"
internal val LoginAlert.key get() = "alert:$id"
