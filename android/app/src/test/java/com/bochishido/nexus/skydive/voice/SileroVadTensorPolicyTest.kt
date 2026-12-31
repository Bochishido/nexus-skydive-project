package com.bochishido.nexus.skydive.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SileroVadTensorPolicyTest {
    @Test
    fun prependsSixtyFourSampleContextAndNormalizesPcm16() {
        val context = FloatArray(64) { -0.25f }
        val window = ShortArray(512) { 16_384 }

        val input = SileroVadTensorPolicy.buildInput(context, window)

        assertEquals(576, input.size)
        assertEquals(-0.25f, input[0], 0f)
        assertEquals(-0.25f, input[63], 0f)
        assertEquals(0.5f, input[64], 0f)
        assertEquals(0.5f, input.last(), 0f)
    }

    @Test
    fun updatesContextFromTheLastSixtyFourInputSamples() {
        val context = FloatArray(64)
        val window = ShortArray(512) { index -> (index * 32).toShort() }

        SileroVadTensorPolicy.updateContext(context, window)

        assertEquals(64, context.size)
        assertEquals(448 * 32f / 32_768f, context.first(), 0f)
        assertEquals(511 * 32f / 32_768f, context.last(), 0f)
    }

    @Test
    fun probabilityMustBeFiniteAndWithinZeroAndOne() {
        assertEquals(0.75f, SileroVadTensorPolicy.validateProbability(0.75f), 0f)
        assertTrue(runCatching { SileroVadTensorPolicy.validateProbability(Float.NaN) }.isFailure)
        assertTrue(runCatching { SileroVadTensorPolicy.validateProbability(1.1f) }.isFailure)
    }
}
