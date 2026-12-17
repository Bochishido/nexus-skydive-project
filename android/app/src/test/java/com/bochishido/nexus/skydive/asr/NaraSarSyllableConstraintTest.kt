package com.bochishido.nexus.skydive.asr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NaraSarSyllableConstraintTest {
    private val gate = NaraSarSyllableConstraint()

    @Test
    fun acceptsSimpleBurmeseTextAndEnglishBoundaries() {
        var state = gate.startState()
        for (character in NaraSarSyllableConstraint.normalize("မင်္ဂလာ hello")) {
            state = gate.step(state, character) ?: error("unexpected rejection at $character")
        }
        assertTrue(gate.canFinish(state))
    }

    @Test
    fun rejectsInvalidWordInitialAsatOnlySyllable() {
        var state = gate.startState()
        for (character in "က်") {
            val next = gate.step(state, character)
            if (next == null) {
                assertTrue(true)
                return
            }
            state = next
        }
        assertFalse(gate.canFinish(state))
    }

    @Test
    fun rejectsRepeatedMarks() {
        var state = gate.startState()
        for (character in "ကာာ") {
            state = gate.step(state, character) ?: run {
                assertTrue(true)
                return
            }
        }
        assertFalse(gate.canFinish(state))
    }

    @Test
    fun acceptsEmptyFinalBoundaryAndPreservesWordResetState() {
        var state = gate.startState()
        state = gate.step(state, 'က') ?: error("onset should be feasible")
        state = gate.step(state, ' ') ?: error("word boundary should close a legal syllable")
        assertNotNull(state)
        assertTrue(gate.canFinish(state))
    }

    @Test
    fun treatsCharactersOutsideTheModelMarkInventoryAsBoundaries() {
        var state = gate.startState()
        state = gate.step(state, 'က') ?: error("onset should be feasible")
        state = gate.step(state, '\u1033')
            ?: error("unlisted Myanmar code point should be a non-Burmese boundary")
        assertTrue(gate.canFinish(state))
    }
}
