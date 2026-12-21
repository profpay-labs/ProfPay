package com.profpay.wallet.presentation.ui.shared

import android.net.Uri
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentLauncherTest {
    @Test
    fun lateAndroidResultIsNeverDeliveredToTheReplacementCallback() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val registry = RecordingRegistry()
            val launcher = DocumentLauncher(registry, ActivityResultContracts.OpenDocument())
            val discarded = Uri.parse("content://test/old")
            val selected = Uri.parse("content://test/current")
            val results = mutableListOf<Uri?>()
            var abandoned = 0

            launcher.launch(arrayOf("*/*"), { abandoned++ }, results::add)
            launcher.launch(arrayOf("*/*"), { abandoned++ }, results::add)
            val (old, current) = registry.requestCodes

            registry.dispatchResult(old, discarded)
            assertTrue(results.isEmpty())
            assertEquals(1, abandoned)

            registry.dispatchResult(current, selected)
            registry.dispatchResult(current, selected)

            assertEquals(listOf(selected), results)
            assertEquals(1, abandoned)
        }
    }

    private class RecordingRegistry : ActivityResultRegistry() {
        val requestCodes = mutableListOf<Int>()

        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            requestCodes.add(requestCode)
        }
    }
}
