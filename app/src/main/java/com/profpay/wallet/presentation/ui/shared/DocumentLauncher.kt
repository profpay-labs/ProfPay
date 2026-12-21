package com.profpay.wallet.presentation.ui.shared

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import java.util.UUID

@Composable
internal fun <I> rememberDocumentLauncher(contract: ActivityResultContract<I, Uri?>): DocumentLauncher<I> {
    val registry = checkNotNull(LocalActivityResultRegistryOwner.current).activityResultRegistry
    val launcher = remember(registry) { DocumentLauncher(registry, contract) }

    DisposableEffect(launcher) {
        onDispose { launcher.cancel() }
    }

    return launcher
}

internal class DocumentLauncher<I>(
    private val registry: ActivityResultRegistry,
    private val contract: ActivityResultContract<I, Uri?>,
) {
    private class Launch<I>(val launcher: ActivityResultLauncher<I>, val onAbandoned: () -> Unit)

    private var active: Launch<I>? = null

    fun launch(input: I, onAbandoned: () -> Unit, onResult: (Uri?) -> Unit) {
        cancel()

        // Новый ключ реестра связывает поздний результат с исходным запуском.
        val key = UUID.randomUUID().toString()
        lateinit var request: Launch<I>
        val launcher = registry.register(key, contract) { uri ->
            if (active !== request) return@register

            active = null
            request.launcher.unregister()
            onResult(uri)
        }
        request = Launch(launcher, onAbandoned)
        active = request

        try {
            launcher.launch(input)
        } catch (error: RuntimeException) {
            if (active === request) cancel()
            throw error
        }
    }

    fun cancel() {
        val request = active ?: return
        active = null

        request.launcher.unregister()
        request.onAbandoned()
    }
}
