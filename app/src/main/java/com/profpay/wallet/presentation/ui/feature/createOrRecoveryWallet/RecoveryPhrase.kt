package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cash.z.ecc.android.bip39.Mnemonics

// Только в памяти экрана. Слова не попадают в Bundle, SavedStateHandle или состояние клавиатуры.
internal class RecoveryPhrase {
    private val dictionary = Mnemonics.getCachedWords(Mnemonics.DEFAULT_LANGUAGE_CODE)
    private var words by mutableStateOf(List(12) { "" })

    var active by mutableIntStateOf(0)
        private set

    var masked by mutableStateOf(false)
    var keyboardOpen by mutableStateOf(true)

    val size get() = words.size
    val current get() = words[active]
    val completed get() = words.count { dictionary.binarySearch(it) >= 0 }
    val ready get() = completed == size
    val validWord get() = isComplete(active)

    val suggestions: List<String>
        get() {
            val prefix = current
            if (masked || prefix.length < 2) return emptyList()

            val match = dictionary.binarySearch(prefix)
            val start = if (match >= 0) match else -match - 1
            var end = start
            while (end < dictionary.size && dictionary[end].startsWith(prefix)) end++

            return dictionary.subList(start, end)
        }

    fun isComplete(index: Int) = dictionary.binarySearch(words[index]) >= 0

    fun isInvalid(index: Int): Boolean {
        val word = words[index]
        if (word.isEmpty()) return false

        val match = dictionary.binarySearch(word)
        if (match >= 0) return false

        return active != index || dictionary.getOrNull(-match - 1)?.startsWith(word) != true
    }

    fun select(index: Int) {
        if (index in words.indices) active = index
    }

    fun canResize(count: Int): Boolean =
        Mnemonics.WordCount.valueOf(count) != null && words.drop(count).all(String::isEmpty)

    fun resize(count: Int) {
        if (!canResize(count)) return

        words = List(count) { words.getOrElse(it) { "" } }
        active = active.coerceAtMost(count - 1)
    }

    fun append(letter: Char) {
        if (letter in 'a'..'z' && current.length < 8) replace(current + letter)
    }

    fun deleteLetter() = replace(current.dropLast(1))

    fun erase() = replace("")

    private fun replace(word: String) {
        words = words.toMutableList().also { it[active] = word }
    }

    fun choose(index: Int, word: String) {
        // Второе быстрое нажатие по старой подсказке не должно заполнить следующую соту.
        if (index != active || word !in suggestions) return

        replace(word)
        advance()
    }

    fun advance() {
        if (!validWord) return

        val next = words.indices.firstOrNull { it > active && !isComplete(it) }
            ?: words.indices.firstOrNull { !isComplete(it) }

        if (next == null) keyboardOpen = false else active = next
    }

    fun paste(text: String): Boolean {
        if (text.length > 1024) return false

        val parts = text.trim().lowercase().split(Regex("""[\s\p{Z}]+"""))
        if (parts.any { word -> word.isEmpty() || word.length > 8 || word.any { it !in 'a'..'z' } }) return false

        if (parts.size == 1) {
            replace(parts.single())
            if (validWord) advance()
            return true
        }

        if (Mnemonics.WordCount.valueOf(parts.size) == null) return false

        words = parts
        val missing = words.indices.firstOrNull { !isComplete(it) }
        active = missing ?: words.lastIndex
        keyboardOpen = missing != null
        return true
    }

    fun submit(onSubmit: (String) -> Unit) {
        // Итоговую проверку контрольной суммы выполняет существующий сценарий восстановления.
        if (ready) onSubmit(words.joinToString(" "))
    }

    fun clear() {
        words = List(12) { "" }
        active = 0
    }

    companion object {
        val lengths = Mnemonics.WordCount.entries.map { it.count }
    }
}
