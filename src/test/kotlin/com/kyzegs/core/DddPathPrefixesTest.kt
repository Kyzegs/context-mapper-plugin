package com.kyzegs.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DddPathPrefixesTest {

    @Test
    fun emptyPrefixesAllowAll() {
        assertTrue(DddPathPrefixes.passes("src/Domain/Model/Foo.php", emptyList()))
    }

    @Test
    fun prefixMatchesNestedFile() {
        val p = listOf("Domain/Model")
        assertTrue(DddPathPrefixes.passes("Domain/Model/AuthenticationSession.php", p))
        assertTrue(DddPathPrefixes.passes("Domain/Model/Read/Account.php", p))
        assertFalse(DddPathPrefixes.passes("Domain/Event/Foo.php", p))
    }
}
