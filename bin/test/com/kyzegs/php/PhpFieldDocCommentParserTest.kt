package com.kyzegs.php

import kotlin.test.Test
import kotlin.test.assertEquals

class PhpFieldDocCommentParserTest {

    @Test
    fun normalizeTypeString_stripsLeadingNullUnion() {
        assertEquals("Foo", PhpFieldDocCommentParser.normalizeTypeString("null|Foo"))
    }

    @Test
    fun normalizeTypeString_stripsTrailingNullUnion() {
        assertEquals("Foo", PhpFieldDocCommentParser.normalizeTypeString("Foo|null"))
    }

    @Test
    fun normalizeTypeString_stripsMiddleNullInUnion() {
        assertEquals("Foo|Bar", PhpFieldDocCommentParser.normalizeTypeString("Foo|null|Bar"))
    }

    @Test
    fun normalizeTypeString_removesLeadingQuestionMark() {
        assertEquals("Foo|Bar", PhpFieldDocCommentParser.normalizeTypeString("?Foo|Bar"))
    }

    @Test
    fun extractLeadingTypeKeepsGenericSpaces() {
        assertEquals(
            "array<int, \\App\\Foo>",
            PhpFieldDocCommentParser.extractLeadingType("array<int, \\App\\Foo> \$items"),
        )
    }

    @Test
    fun extractLeadingTypeKeepsNestedGenericType() {
        assertEquals(
            "\\Doctrine\\Common\\Collections\\Collection<int, \\App\\Foo>",
            PhpFieldDocCommentParser.extractLeadingType(
                "\\Doctrine\\Common\\Collections\\Collection<int, \\App\\Foo> \$items collection",
            ),
        )
    }
}
