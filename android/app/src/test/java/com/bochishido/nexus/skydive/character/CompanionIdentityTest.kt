package com.bochishido.nexus.skydive.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionIdentityTest {
    @Test
    fun offersSeveralDistinctNames() {
        assertTrue(CompanionIdentity.nameOptions.size >= 3)
        assertEquals(CompanionIdentity.nameOptions.size, CompanionIdentity.nameOptions.distinct().size)
    }

    @Test
    fun onlyOfferedNamesCanBeSaved() {
        CompanionIdentity.nameOptions.forEach { name ->
            assertTrue(CompanionIdentity.isValidName(name))
        }
        assertFalse(CompanionIdentity.isValidName(""))
        assertFalse(CompanionIdentity.isValidName("NEXUS"))
        assertFalse(CompanionIdentity.isValidName("custom<script>"))
    }
}
