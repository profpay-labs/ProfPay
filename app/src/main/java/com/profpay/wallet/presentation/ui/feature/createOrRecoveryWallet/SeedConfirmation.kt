package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

internal class SeedConfirmation(private val words: List<String>, random: Random = Random.Default) {
    class Question(val position: Int, val choices: List<String>) {
        var answer by mutableStateOf<String?>(null)
            internal set
    }

    init {
        require(words.size == 12)
    }

    // Выбираем позицию внутри тройки. Одинаковые слова могут встречаться в разных тройках.
    val questions = words.indices.chunked(3).map { indices ->
        Question(
            position = indices.random(random) + 1,
            choices = indices.map(words::get).distinct().shuffled(random),
        )
    }

    var active by mutableIntStateOf(0)
        private set

    var mismatch by mutableStateOf(false)
        private set

    private var submitted by mutableStateOf(false)

    val answeredCount get() = questions.count { it.answer != null }
    val canCheck get() = !submitted && answeredCount == questions.size

    fun select(index: Int) {
        if (!submitted) active = index
    }

    fun choose(index: Int, word: String) {
        // Во время анимации предыдущий ряд кнопок ещё может получить нажатие.
        if (submitted || index != active) return

        val question = questions[index]
        if (word !in question.choices) return

        if (question.answer != word) mismatch = false
        question.answer = word

        val next = questions.indices.firstOrNull { it > index && questions[it].answer == null }
            ?: questions.indexOfFirst { it.answer == null }
        if (next >= 0) active = next
    }

    fun confirm(): Boolean {
        if (!canCheck) return false

        mismatch = questions.any { it.answer != words[it.position - 1] }
        submitted = !mismatch
        return submitted
    }
}
