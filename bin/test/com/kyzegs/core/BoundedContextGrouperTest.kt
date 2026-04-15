package com.kyzegs.core

import kotlin.test.Test
import kotlin.test.assertEquals

class BoundedContextGrouperTest {

    @Test
    fun perImmediateSubfolder() {
        val info = PhpClassInfo("App\\Foo", "src/ModuleA/Class.php")
        val key = BoundedContextGrouper.groupingKey(
            info,
            BoundedContextGroupingStrategy.PER_IMMEDIATE_SUBFOLDER,
            namespaceDepth = 1,
        )
        assertEquals("src", key)
    }

    @Test
    fun singleContext() {
        val info = PhpClassInfo("App\\Foo", "a/b.php")
        val key = BoundedContextGrouper.groupingKey(
            info,
            BoundedContextGroupingStrategy.SINGLE_CONTEXT,
            namespaceDepth = 1,
        )
        assertEquals(BoundedContextGrouper.SINGLE_CONTEXT_KEY, key)
    }

    @Test
    fun perNamespaceSegment() {
        val info = PhpClassInfo("Vendor\\Module\\Sub\\Foo", "x.php")
        val key = BoundedContextGrouper.groupingKey(
            info,
            BoundedContextGroupingStrategy.PER_NAMESPACE_SEGMENT,
            namespaceDepth = 2,
        )
        assertEquals("Vendor_Module", key)
    }
}
