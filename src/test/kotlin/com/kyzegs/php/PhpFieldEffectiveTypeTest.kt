package com.kyzegs.php

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhpFieldEffectiveTypeTest {

    @Test
    fun prefersDocWhenDocAddsCollectionGenerics() {
        val declared = "\\Doctrine\\Common\\Collections\\ArrayCollection"
        val doc = "\\Doctrine\\Common\\Collections\\Collection<int, \\App\\Charge>"
        assertTrue(PhpFieldEffectiveType.shouldPreferPhpDocOverDeclared(declared, doc))
    }

    @Test
    fun prefersDocWhenDeclaredIsBareClassNameAndDocHasGenerics() {
        val declared = "ArrayCollection"
        val doc = "Collection<int, Charge>"
        assertTrue(PhpFieldEffectiveType.shouldPreferPhpDocOverDeclared(declared, doc))
    }

    @Test
    fun doesNotPreferWhenIdentical() {
        assertFalse(
            PhpFieldEffectiveType.shouldPreferPhpDocOverDeclared(
                "\\App\\Charge",
                "\\App\\Charge",
            ),
        )
    }

    @Test
    fun prefersDocForUntypedProperty() {
        assertTrue(PhpFieldEffectiveType.shouldPreferPhpDocOverDeclared("", "array<int, string>"))
        assertTrue(PhpFieldEffectiveType.shouldPreferPhpDocOverDeclared("mixed", "\\App\\Foo"))
    }
}
