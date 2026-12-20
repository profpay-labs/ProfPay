package com.profpay.data.user.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceDisplayNameTest {
    @Test
    fun modelIncludesManufacturerWithoutDuplicatingItsName() {
        assertEquals("Google Pixel 9a", deviceDisplayName("Google", "Pixel 9a"))
        assertEquals("Samsung Galaxy S24", deviceDisplayName("samsung", "Samsung Galaxy S24"))
        assertEquals("Samsung SM-S921B", deviceDisplayName("samsung", "SM-S921B"))
        assertEquals("Pixel 9a", deviceDisplayName("unknown", "Pixel 9a"))
        assertEquals(null, deviceDisplayName("", "unknown"))
    }
}
