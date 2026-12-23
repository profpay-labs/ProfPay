package com.profpay.wallet.presentation.ui.shared.utils

import com.profpay.core.ui.clipboard.sensitiveTextClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveClipboardTest {
    @Test
    fun sensitiveClipKeepsTheTextAndSetsTheSystemMarker() {
        val clip = sensitiveTextClip("synthetic clipboard value")

        assertEquals("synthetic clipboard value", clip.getItemAt(0).text)
        assertTrue(checkNotNull(clip.description.extras).getBoolean("android.content.extra.IS_SENSITIVE"))
    }
}
