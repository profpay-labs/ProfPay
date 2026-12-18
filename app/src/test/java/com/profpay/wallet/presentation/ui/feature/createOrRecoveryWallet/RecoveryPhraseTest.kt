package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import cash.z.ecc.android.bip39.Mnemonics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecoveryPhraseTest {
    private val phrase = RecoveryPhrase()

    @Test
    fun prefixNarrowsLocallyWithoutCompletingOrAdvancingByItself() {
        phrase.append('w')
        assertTrue(phrase.suggestions.isEmpty())

        phrase.append('o')
        assertEquals(10, phrase.suggestions.size)
        assertTrue(phrase.suggestions.all { it.startsWith("wo") })
        assertTrue("world" in phrase.suggestions)

        phrase.append('r')
        assertEquals(5, phrase.suggestions.size)
        phrase.append('l')
        assertTrue(phrase.suggestions.single() == "world")
        assertFalse(phrase.validWord)
        assertEquals(0, phrase.active)

        phrase.choose(0, "world")
        phrase.choose(0, "world")
        assertEquals(1, phrase.completed)
        assertEquals(1, phrase.active)
        assertTrue(phrase.current.isEmpty())
    }

    @Test
    fun maskingRemovesMatchesAndRejectsLateSelections() {
        phrase.append('w')
        phrase.append('o')
        phrase.masked = true
        assertTrue(phrase.suggestions.isEmpty())
        phrase.choose(0, "world")
        assertEquals(0, phrase.completed)

        phrase.masked = false
        phrase.append('z')
        assertTrue(phrase.isInvalid(0))

        phrase.deleteLetter()
        assertFalse(phrase.isInvalid(0))

        phrase.select(1)
        assertTrue(phrase.isInvalid(0))

        phrase.advance()
        assertEquals(1, phrase.active)
    }

    @Test
    fun changingLengthOrPastingMalformedTextCannotSilentlyTruncateTheDraft() {
        phrase.resize(24)
        phrase.select(23)
        phrase.append('w')
        phrase.resize(12)

        assertEquals(24, phrase.size)
        assertFalse(phrase.paste("   "))
        assertFalse(phrase.paste("x x"))
        assertFalse(phrase.paste("123"))
        assertFalse(phrase.paste("z".repeat(1025)))
        assertTrue(phrase.current == "w")

        phrase.erase()
        phrase.resize(12)

        assertEquals(11, phrase.active)
        assertFalse(phrase.ready)
        phrase.submit { error("Неполная фраза передана на проверку") }
    }

    @Test
    fun allSupportedLengthsPreserveWordOrderAndRequireExplicitSubmission() {
        for (length in Mnemonics.WordCount.entries) {
            val code = Mnemonics.MnemonicCode(length)
            try {
                val words = code.words.map { String(it) }
                assertTrue(phrase.paste(words.joinToString(" \n\t ").uppercase()))
                assertTrue(phrase.ready)
                assertFalse(phrase.keyboardOpen)
                assertEquals(length.count, phrase.completed)

                var submissions = 0
                phrase.submit {
                    assertTrue(it.split(' ') == words)
                    submissions++
                }
                assertEquals(1, submissions)

                phrase.clear()
                assertEquals(0, phrase.completed)
                assertTrue(phrase.current.isEmpty())
            } finally {
                code.clear()
            }
        }
    }

    @Test
    fun correctingAnUnknownWordReturnsToTheOtherGap() {
        val parts = MutableList(12) { "zz" }
        assertTrue(phrase.paste(parts.joinToString(" ")))
        assertTrue(phrase.isInvalid(0))
        assertTrue(phrase.keyboardOpen)

        phrase.select(11)
        assertTrue(phrase.paste("WORLD"))
        assertEquals(0, phrase.active)
        assertEquals(1, phrase.completed)
    }
}
