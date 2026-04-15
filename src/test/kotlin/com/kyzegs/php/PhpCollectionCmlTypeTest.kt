package com.kyzegs.php

import kotlin.test.Test
import kotlin.test.assertEquals

class PhpCollectionCmlTypeTest {

    @Test
    fun resolvesArraySuffixAsList() {
        assertCmlType("List<Charge>", "\\App\\Entity\\Charge[]")
    }

    @Test
    fun resolvesNestedArraySuffixAsNestedList() {
        assertCmlType("List<List<Charge>>", "\\App\\Entity\\Charge[][]")
    }

    @Test
    fun resolvesArrayGenericAsList() {
        assertCmlType("List<Charge>", "array<\\App\\Entity\\Charge>")
        assertCmlType("List<Charge>", "array<int, \\App\\Entity\\Charge>")
        assertCmlType("List<Charge>", "array<string, \\App\\Entity\\Charge>")
    }

    @Test
    fun resolvesListGenericsAsList() {
        assertCmlType("List<Charge>", "list<\\App\\Entity\\Charge>")
        assertCmlType("List<Charge>", "non-empty-list<\\App\\Entity\\Charge>")
    }

    @Test
    fun resolvesIterableAndTraversableAsList() {
        assertCmlType("List<Charge>", "iterable<\\App\\Entity\\Charge>")
        assertCmlType("List<Charge>", "Traversable<int, \\App\\Entity\\Charge>")
    }

    @Test
    fun resolvesDoctrineCollectionsAsList() {
        assertCmlType("List<Charge>", "\\Doctrine\\Common\\Collections\\Collection<int, \\App\\Entity\\Charge>")
        assertCmlType("List<Charge>", "\\Doctrine\\Common\\Collections\\ArrayCollection<int, \\App\\Entity\\Charge>")
    }

    @Test
    fun resolvesSetLikeCollectionsAsSet() {
        assertCmlType("Set<Charge>", "\\SplObjectStorage<\\App\\Entity\\Charge, string>")
        assertCmlType("Set<Charge>", "\\Ds\\Set<\\App\\Entity\\Charge>")
    }

    @Test
    fun unknownArrayElementFallsBackToMixedList() {
        assertCmlType("List<mixed>", "array")
        assertCmlType("List<mixed>", "list")
    }

    @Test
    fun ignoresNullUnionWhenResolvingCollection() {
        assertCmlType("List<Charge>", "null|array<int, \\App\\Entity\\Charge>")
        assertCmlType("List<Charge>", "?array<int, \\App\\Entity\\Charge>")
    }

    @Test
    fun mapsPhpDateTimeClassesToCmlDateTime() {
        assertCmlType("DateTime", "\\DateTimeImmutable")
        assertCmlType("DateTime", "DateTime")
        assertCmlType("DateTime", "\\DateTimeInterface")
    }

    @Test
    fun extractTopLevelGenericArgsRespectsNestedAngles() {
        val inner = "int, ArrayCollection<string, \\App\\Foo>"
        val args = PhpCollectionCmlType.extractTopLevelGenericArgs(inner)
        assertEquals(listOf("int", "ArrayCollection<string, \\App\\Foo>"), args)
    }

    @Test
    fun extractTopLevelGenericArgsSimple() {
        assertEquals(
            listOf("int", "\\App\\Entity\\Charge"),
            PhpCollectionCmlType.extractTopLevelGenericArgs("int, \\App\\Entity\\Charge"),
        )
    }

    private fun assertCmlType(expected: String, signature: String) {
        assertEquals(expected, PhpCollectionCmlType.resolveSignatureForCml(signature).render())
    }
}
