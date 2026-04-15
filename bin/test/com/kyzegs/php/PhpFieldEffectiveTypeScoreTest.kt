package com.kyzegs.php

import kotlin.test.Test
import kotlin.test.assertTrue

class PhpFieldEffectiveTypeScoreTest {

    @Test
    fun collectionWithGenericsScoresHigherThanMixed() {
        val sDoc = "Collection<int, Charge>"
        val sMixed = "mixed"
        assertTrue(PhpFieldEffectiveType.scoreTypeString(sDoc) > PhpFieldEffectiveType.scoreTypeString(sMixed))
    }
}
