package com.profpay.domain.user.exception

sealed class ProfileDeviceAccessDenied : Exception() {
    data object FirstDeviceRequired : ProfileDeviceAccessDenied()
    data object TrustedDeviceRequired : ProfileDeviceAccessDenied()
}
