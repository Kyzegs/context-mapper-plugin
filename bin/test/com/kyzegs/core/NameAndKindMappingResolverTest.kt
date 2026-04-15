package com.kyzegs.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class NameAndKindMappingResolverTest {

    @Test
    fun folderSegmentMatchAppliesPrefix() {
        val result = NameAndKindMappingResolver.resolve(
            PhpClassInfo("App\\Orders\\Order", "src/Read/Order.php"),
            listOf(
                NameAndKindMappingRule(
                    enabled = true,
                    matchType = NameAndKindMatchType.FOLDER_SEGMENT,
                    pattern = "Read",
                    prefix = "Read",
                ),
            ),
        )

        assertEquals("Read", result.prefix)
        assertEquals(CmlClassKindOverride.AUTO, result.kind)
    }

    @Test
    fun pathGlobMatchAppliesPrefix() {
        val result = NameAndKindMappingResolver.resolve(
            PhpClassInfo("App\\Orders\\Order", "src/Write/Order.php"),
            listOf(
                NameAndKindMappingRule(
                    enabled = true,
                    matchType = NameAndKindMatchType.PATH_GLOB,
                    pattern = "**/Write/**",
                    prefix = "Write",
                ),
            ),
        )

        assertEquals("Write", result.prefix)
    }

    @Test
    fun fqnRegexMatchAppliesValueObjectKind() {
        val result = NameAndKindMappingResolver.resolve(
            PhpClassInfo("App\\Orders\\Money", "src/Orders/Money.php"),
            listOf(
                NameAndKindMappingRule(
                    enabled = true,
                    matchType = NameAndKindMatchType.FQN_REGEX,
                    pattern = "Money$",
                    kind = CmlClassKindOverride.VALUE_OBJECT,
                ),
            ),
        )

        assertEquals(CmlClassKindOverride.VALUE_OBJECT, result.kind)
    }

    @Test
    fun firstMatchingRuleWins() {
        val result = NameAndKindMappingResolver.resolve(
            PhpClassInfo("App\\Orders\\Order", "src/Read/Order.php"),
            listOf(
                NameAndKindMappingRule(true, NameAndKindMatchType.FOLDER_SEGMENT, "Read", prefix = "Read"),
                NameAndKindMappingRule(true, NameAndKindMatchType.PATH_GLOB, "**/Read/**", prefix = "Write"),
            ),
        )

        assertEquals("Read", result.prefix)
    }

    @Test
    fun invalidRegexAndGlobAreRejected() {
        assertNotNull(
            NameAndKindMappingResolver.firstValidationError(
                listOf(
                    NameAndKindMappingRule(
                        enabled = true,
                        matchType = NameAndKindMatchType.FQN_REGEX,
                        pattern = "[",
                        prefix = "Read",
                    ),
                ),
            ),
        )
        assertNotNull(
            NameAndKindMappingResolver.firstValidationError(
                listOf(
                    NameAndKindMappingRule(
                        enabled = true,
                        matchType = NameAndKindMatchType.PATH_GLOB,
                        pattern = "[",
                        prefix = "Read",
                    ),
                ),
            ),
        )
    }
}
