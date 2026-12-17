package com.bochishido.nexus.skydive.asr

/*
 * Port derived from Nara SAR sar_syllables.py.
 * Copyright 2026 Nara contributors.
 * Modified for Kotlin/Android integration by the NEXUS Skydive project.
 * SPDX-License-Identifier: Apache-2.0
 */

import java.text.Normalizer

internal data class NaraSarSyllableState(
    val buffer: String,
    val wordInitial: Boolean,
)

/**
 * Kotlin port of the Nara SAR Burmese structural syllable gate.
 * This is a beam-search constraint, not a general Burmese spelling validator.
 */
internal class NaraSarSyllableConstraint {
    private val doubledMark = Regex("([" + MARKS + "])\\1")
    private val markPileup = Regex("[ုူ]{2,}|[ိီ]{2,}|[ာါ]{2,}|[ေဲ]{2,}")
    private val asatAllowed = Regex(
        "(?:[" + CONS_RANGE + EXTRA_CONS + INDEP_RANGE + "][" + MEDIALS + "]*|[ာါ])[" + TONES + "]?်",
    )
    private val medialOrder = Regex("ျ?ြ?ွ?ှ?")
    private val noNucleus = Regex("^[" + ONSET_PATTERN + "][" + MEDIALS + "]*်[" + TONES + "]?$")
    private val onsetAfterAsat = Regex("်[" + ONSET_PATTERN + "]")

    fun startState(): Set<NaraSarSyllableState> =
        setOf(NaraSarSyllableState("", true))

    fun step(
        states: Set<NaraSarSyllableState>,
        character: Char,
    ): Set<NaraSarSyllableState>? = step(states, character.toString())

    /** Empty decoder symbols and one-code-point supplementary symbols are boundaries. */
    fun step(
        states: Set<NaraSarSyllableState>,
        character: String,
    ): Set<NaraSarSyllableState>? {
        if (character.codePointCount(0, character.length) > 1) return null
        if (character.isEmpty() || !isPoliced(character[0])) {
            val resetChar = character.firstOrNull()
            if (states.none { it.buffer.isEmpty() || isDone(it.buffer, it.wordInitial) }) {
                return null
            }
            return setOf(NaraSarSyllableState("", resetChar?.let { it in WORD_RESET } == true))
        }

        val mark = character[0]
        val next = LinkedHashSet<NaraSarSyllableState>()
        for (state in states) {
            val grown = state.buffer + mark
            if (isFeasible(grown)) {
                next.add(NaraSarSyllableState(grown, state.wordInitial))
            }
            val nextWordInitial = if (state.buffer.isEmpty()) state.wordInitial else false
            if ((state.buffer.isEmpty() || isDone(state.buffer, state.wordInitial)) &&
                isFeasible(mark.toString())
            ) {
                next.add(NaraSarSyllableState(mark.toString(), nextWordInitial))
            }
        }
        return next.takeIf { it.isNotEmpty() }
    }

    fun canFinish(states: Set<NaraSarSyllableState>): Boolean =
        states.any { it.buffer.isEmpty() || isDone(it.buffer, it.wordInitial) }

    private fun isFeasible(text: String): Boolean {
        if (text.isEmpty() || text.length > MAX_SYLLABLE_LENGTH) return false
        if (!marksOk(text) || !asatOk(text)) return false
        if (!isOnset(text.first())) return false
        return true
    }

    private fun isDone(text: String, wordInitial: Boolean): Boolean {
        if (text.isEmpty() || text.length > MAX_SYLLABLE_LENGTH) return false
        if (!isOnset(text.first()) || text.last() == VIRAMA) return false
        if (!marksOk(text) || !asatOk(text)) return false
        if (wordInitial && noNucleus.matches(text)) return false
        return true
    }

    private fun marksOk(text: String): Boolean {
        if (doubledMark.containsMatchIn(text) ||
            markPileup.containsMatchIn(text) ||
            onsetAfterAsat.containsMatchIn(text)
        ) return false
        if (text.count { it == ASAT } > 2) return false
        val medials = text.filter { it in MEDIAL_CHARACTERS }
        return medialOrder.matches(medials)
    }

    private fun asatOk(text: String): Boolean {
        for (index in text.indices) {
            if (text[index] == ASAT &&
                !asatAllowed.containsMatchIn(text.substring(0, index + 1))
            ) return false
        }
        return true
    }

    private fun isPoliced(character: Char): Boolean =
        isOnset(character) || character in MARK_CHARACTERS

    private fun isOnset(character: Char): Boolean =
        character in 'က'..'အ' ||
            character in 'ဣ'..'ဪ' ||
            character == 'ဿ' ||
            character in 'ၐ'..'ၙ' ||
            character in SYMBOL_CHARACTERS

    companion object {
        private const val MAX_SYLLABLE_LENGTH = 10
        private const val CONS_RANGE = "က-အ"
        private const val INDEP_RANGE = "ဣ-ဪ"
        private const val EXTRA_CONS = "ဿၐ-ၙ"
        private const val SYMBOLS = "၌၍၎၏"
        private const val VIRAMA = '္'
        private const val ASAT = '်'
        private const val MEDIALS = "ျြွှ"
        private const val TONES = "့း"
        private const val MARKS = "ါာိီုူေဲံ့းျြွှ်္"
        private const val ONSET_PATTERN = "က-အဣ-ဪ၌၍၎၏ဿၐ-ၙ"
        private const val MEDIAL_CHARACTERS = "ျြွှ"
        private val SYMBOL_CHARACTERS = SYMBOLS.toSet()
        private val MARK_CHARACTERS = MARKS.toSet()
        private val WORD_RESET = setOf(' ', '\t', '\n', '\r', '\u00a0', '\u200b', '။', '၊')

        fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
    }
}
