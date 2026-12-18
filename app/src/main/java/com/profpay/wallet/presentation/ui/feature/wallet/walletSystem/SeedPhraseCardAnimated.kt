package com.profpay.wallet.presentation.ui.feature.wallet.walletSystem

import android.content.ClipData
import android.content.ClipDescription
import android.os.PersistableBundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun WalletSeed(loadSeed: suspend () -> String, onHide: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var phrase by remember { mutableStateOf<String?>(null) }
    var copyResult by remember { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { onHide() }

    LaunchedEffect(Unit) {
        phrase = try {
            loadSeed().trim()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Сообщения хранилища и криптопровайдера могут содержать закрытые данные.
            ""
        }
    }

    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val value = phrase
        when {
            value == null -> CircularProgressIndicator()
            value.isEmpty() -> Text("Не удалось открыть сид-фразу. Попробуйте ещё раз.", color = colors.error)
            else -> {
                Text(
                    text = "Никому не сообщайте эти слова. С их помощью можно получить доступ к кошельку.",
                    color = colors.onBackground,
                    style = MaterialTheme.typography.bodyMedium,
                )

                SeedWords(value)

                Button(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    onClick = {
                        scope.launch {
                            val clip = ClipData.newPlainText("", value)
                            clip.description.extras = PersistableBundle().apply {
                                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                            }

                            copyResult = try {
                                clipboard.setClipEntry(clip.toClipEntry())
                                "Скопировано"
                            } catch (_: SecurityException) {
                                "Не удалось скопировать"
                            }
                        }
                    },
                ) {
                    Text(copyResult ?: "Скопировать")
                }
            }
        }

        TextButton(onClick = onHide, modifier = Modifier.fillMaxWidth()) {
            Text("Скрыть сид-фразу")
        }
    }
}

@Composable
private fun SeedWords(phrase: String) {
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(Modifier.fillMaxWidth().background(colors.surface, RoundedCornerShape(18.dp)).padding(12.dp)) {
        val columns = (maxWidth / (104.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, 3)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            phrase.split(' ').chunked(columns).forEachIndexed { row, words ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    words.forEachIndexed { column, word ->
                        Text(
                            text = "${row * columns + column + 1}. $word",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}
