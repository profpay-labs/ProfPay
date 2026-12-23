package com.profpay.wallet.presentation.ui.screens.settings

import com.profpay.feature.settings.presentation.security.devices.components.devicePlace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DevicePlaceTest {
    @Test
    fun unknownLocationsStayUnknownAndCountryOnlyIsStillUseful() {
        assertEquals("Место не определено", devicePlace(null, null))
        assertEquals("Россия", devicePlace(null, "Россия"))
        assertEquals("Москва, Россия", devicePlace("Москва", "Россия"))
        assertEquals("Сингапур", devicePlace("Сингапур", "Сингапур"))
    }
}
