package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SeedConfirmationTest {
    private val words = List(12) { "demo-${it + 1}" }
    private val check = SeedConfirmation(words, Random(42))

    @Test
    fun eachPositionAndItsChoicesBelongToTheirOwnGroupEvenWithRepeatedWords() {
        val repeated = List(12) { "demo-${it % 2}" }
        val random = Random(23)

        repeat(50) {
            val challenge = SeedConfirmation(repeated, random)
            assertEquals(4, challenge.questions.size)

            challenge.questions.forEachIndexed { index, question ->
                val first = index * 3
                assertTrue(question.position - 1 in first until first + 3)
                assertEquals(repeated.subList(first, first + 3).distinct().sorted(), question.choices.sorted())
                challenge.choose(index, repeated[question.position - 1])
            }
            assertTrue(challenge.confirm())
        }
    }

    @Test
    fun answeringOutOfOrderSkipsFilledCellsAndIgnoresOutgoingChoices() {
        assertFalse(check.confirm())
        check.select(2)
        answer(2)
        assertEquals(3, check.active)

        check.choose(2, check.questions[2].choices.first())
        check.choose(3, words.first())
        assertEquals(1, check.answeredCount)
        answer(3)
        assertEquals(0, check.active)

        answer(0)
        assertFalse(check.canCheck)
        answer(1)
        assertEquals(1, check.active)
        assertTrue(check.confirm())
        assertFalse(check.confirm())
    }

    @Test
    fun mismatchCanBeCorrectedWithoutLosingTheOtherAnswers() {
        val first = check.questions.first()
        check.choose(0, first.choices.first { it != words[first.position - 1] })
        (1..3).forEach(::answer)

        assertTrue(check.canCheck)
        assertFalse(check.confirm())
        assertTrue(check.mismatch)

        check.select(0)
        answer(0)
        assertFalse(check.mismatch)
        assertTrue(check.confirm())
        assertFalse(check.canCheck)
    }

    private fun answer(index: Int) {
        check.choose(index, words[check.questions[index].position - 1])
    }
}
