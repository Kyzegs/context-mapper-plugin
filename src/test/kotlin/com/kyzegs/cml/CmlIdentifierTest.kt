package com.kyzegs.cml

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CmlIdentifierTest {

    @Test
    fun sanitizeReplacesInvalidCharacters() {
        val s = CmlIdentifier.sanitize("my-context/Name")
        assertTrue(s.matches(Regex("[A-Za-z][A-Za-z0-9_]*")))
    }

    @Test
    fun sanitizeLeadingDigit() {
        assertTrue(CmlIdentifier.sanitize("1Up").startsWith("N"))
    }

    @Test
    fun relationshipNameStable() {
        assertEquals(
            CmlIdentifier.relationshipName("A", "B", 1),
            CmlIdentifier.relationshipName("A", "B", 1),
        )
    }
}
