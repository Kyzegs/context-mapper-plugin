package com.kyzegs.php

import com.intellij.openapi.project.Project
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.resolve.types.PhpType
import com.kyzegs.cml.CmlType

/**
 * Maps PHP collection / iterable types to Context Mapper List / Set types.
 *
 * Important: do not base collection decisions on [PhpType.toString]. PhpStorm intentionally strips
 * parametrized parts there, so `array<int, Foo>` becomes `Foo[]` or `array` depending on context.
 */
internal object PhpCollectionCmlType {

    data class Resolved(
        val type: CmlType,
        val referencedFqns: Set<String> = emptySet(),
    )

    private val KNOWN_LIST_WRAPPER_FQNS = setOf(
        "Doctrine\\Common\\Collections\\ArrayCollection",
        "Doctrine\\Common\\Collections\\Collection",
        "Doctrine\\Common\\Collections\\ReadableCollection",
        "Doctrine\\Common\\Collections\\Selectable",
        "ArrayObject",
    ).map { canonicalPhpFqn(it).lowercase() }.toSet()

    private val KNOWN_LIST_WRAPPER_NAMES = setOf(
        "ArrayCollection",
        "Collection",
        "ReadableCollection",
        "Selectable",
        "ArrayObject",
    )

    private val ITERATOR_AGGREGATE = "IteratorAggregate"
    private val ARRAY_ACCESS = "ArrayAccess"
    private val COUNTABLE = "Countable"

    fun formatForCml(type: PhpType, project: Project, index: PhpIndex): String =
        resolveForCml(PhpFieldEffectiveType.EffectiveType(type), project, index).type.render()

    fun formatForCml(fieldType: PhpFieldEffectiveType.EffectiveType, project: Project, index: PhpIndex): String =
        resolveForCml(fieldType, project, index).type.render()

    fun resolveForCml(
        fieldType: PhpFieldEffectiveType.EffectiveType,
        project: Project,
        index: PhpIndex,
    ): Resolved {
        val signatures = collectSignatures(fieldType, project)
        val resolved = resolveBest(signatures, index) ?: Resolved(CmlType.Named("mixed"))
        return if (fieldType.nullable) {
            resolved.copy(type = CmlType.Nullable(resolved.type))
        } else {
            resolved
        }
    }

    fun referencesExportedModel(
        fieldType: PhpFieldEffectiveType.EffectiveType,
        project: Project,
        index: PhpIndex,
        exportFqns: Set<String>,
    ): Boolean {
        val exported = exportFqns.mapTo(mutableSetOf()) { canonicalPhpFqn(it) }
        return resolveForCml(fieldType, project, index).referencedFqns.any { canonicalPhpFqn(it) in exported }
    }

    fun referencesExportedModel(
        type: PhpType,
        project: Project,
        index: PhpIndex,
        exportFqns: Set<String>,
    ): Boolean =
        referencesExportedModel(PhpFieldEffectiveType.EffectiveType(type), project, index, exportFqns)

    fun referencedPhpClasses(
        fieldType: PhpFieldEffectiveType.EffectiveType,
        project: Project,
        index: PhpIndex,
    ): Set<PhpClass> {
        val signatures = collectSignatures(fieldType, project)
        return resolveBest(signatures, index)
            ?.referencedFqns
            .orEmpty()
            .mapNotNullTo(linkedSetOf()) { resolveClass(it, index) }
    }

    internal fun resolveSignatureForCml(signature: String): CmlType =
        resolveBest(listOf(signature), index = null)?.type ?: CmlType.Named("mixed")

    private fun collectSignatures(fieldType: PhpFieldEffectiveType.EffectiveType, project: Project): List<String> {
        val out = linkedSetOf<String>()
        fieldType.rawSignatures
            .map { it.trim() }
            .filterTo(out) { it.isNotEmpty() }

        fieldType.type.getTypesWithParametrisedParts()
            .map { it.trim() }
            .filterTo(out) { it.isNotEmpty() }
        fieldType.type.global(project).getTypesWithParametrisedParts()
            .map { it.trim() }
            .filterTo(out) { it.isNotEmpty() }
        return out.toList()
    }

    private fun resolveBest(signatures: List<String>, index: PhpIndex?): Resolved? =
        signatures
            .flatMap { splitTopLevelUnion(it) }
            .mapNotNull { resolveSignature(it, index) }
            .maxByOrNull { scoreResolved(it) }

    private fun resolveSignature(signature: String, index: PhpIndex?): Resolved? {
        var s = signature.trim()
        if (s.isEmpty()) return null
        s = stripIncompleteTypeMarkers(s)
        s = stripLeadingNullable(s)
        s = stripSurroundingParens(s)
        if (isNullType(s)) return null

        val pluralDepth = pluralDepth(s)
        if (pluralDepth > 0) {
            val inner = s.dropLast(pluralDepth * 2)
            val resolvedInner = resolveBest(splitTopLevelUnion(stripSurroundingParens(inner)), index)
                ?: namedType("mixed", index)
            return (1..pluralDepth).fold(resolvedInner) { acc, _ ->
                Resolved(CmlType.ListOf(acc.type), acc.referencedFqns)
            }
        }

        val base = baseType(s)
        if (base.isEmpty()) return null
        val args = parameterizedArgs(s)

        if (isNullType(base)) return null
        if (isArrayKeyword(base)) {
            return listOfElement(args.lastOrNull() ?: args.firstOrNull(), index)
        }
        if (isListKeyword(base)) {
            return listOfElement(args.firstOrNull(), index)
        }
        if (isIterableKeyword(base) || isTraversable(base)) {
            return listOfElement(args.lastOrNull() ?: args.firstOrNull(), index)
        }
        if (isSplObjectStorage(base)) {
            return setOfElement(args.firstOrNull(), index)
        }
        if (isSetWrapper(base)) {
            return setOfElement(args.firstOrNull(), index)
        }

        val clazz = index?.let { resolveClass(base, it) }
        if (isKnownListWrapper(base) || clazz?.let { isKnownDoctrineOrArrayObject(it) || isPhpCollectionLike(it) } == true) {
            return listOfElement(args.lastOrNull() ?: args.firstOrNull(), index)
        }

        return namedType(base, index)
    }

    private fun listOfElement(elementSignature: String?, index: PhpIndex?): Resolved {
        val element = elementSignature
            ?.let { resolveBest(splitTopLevelUnion(it), index) }
            ?: namedType("mixed", index)
        return Resolved(CmlType.ListOf(element.type), element.referencedFqns)
    }

    private fun setOfElement(elementSignature: String?, index: PhpIndex?): Resolved {
        val element = elementSignature
            ?.let { resolveBest(splitTopLevelUnion(it), index) }
            ?: namedType("mixed", index)
        return Resolved(CmlType.SetOf(element.type), element.referencedFqns)
    }

    private fun namedType(rawBase: String, index: PhpIndex?): Resolved {
        val base = stripLeadingNullable(stripIncompleteTypeMarkers(rawBase.trim()))
        val display = simplifyNamedType(base)
        val referenced = if (isPrimitiveOrMixed(base)) {
            emptySet()
        } else {
            val resolved = index?.let { resolveClass(base, it)?.fqn }
            setOfNotNull(resolved ?: base.takeIf { it.contains('\\') }).mapTo(linkedSetOf()) { canonicalPhpFqn(it) }
        }
        return Resolved(CmlType.Named(display), referenced)
    }

    private fun scoreResolved(resolved: Resolved): Int {
        val rendered = resolved.type.render()
        var score = rendered.length.coerceAtMost(80)
        if (rendered.contains("mixed")) score -= 40
        val type = when (val t = resolved.type) {
            is CmlType.Nullable -> t.inner
            else -> t
        }
        if (type is CmlType.ListOf || type is CmlType.SetOf) score += 50
        if (resolved.referencedFqns.isNotEmpty()) score += 30
        return score
    }

    private fun baseType(typeWithMaybeGenerics: String): String {
        val trimmed = typeWithMaybeGenerics.trim()
        val genericStart = trimmed.indexOf('<')
        val rawBase = if (genericStart >= 0) trimmed.substring(0, genericStart) else trimmed
        return rawBase
            .substringBefore('|')
            .substringBefore('&')
            .trim()
    }

    private fun parameterizedArgs(typeWithMaybeGenerics: String): List<String> {
        if (!PhpType.hasParameterizedPart(typeWithMaybeGenerics)) return emptyList()
        return PhpType.getParametrizedParts(typeWithMaybeGenerics).map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun splitTopLevelUnion(raw: String): List<String> {
        val result = mutableListOf<String>()
        var depthAngle = 0
        var depthParen = 0
        var depthBracket = 0
        var start = 0
        for (i in raw.indices) {
            when (raw[i]) {
                '<' -> depthAngle++
                '>' -> depthAngle = (depthAngle - 1).coerceAtLeast(0)
                '(' -> depthParen++
                ')' -> depthParen = (depthParen - 1).coerceAtLeast(0)
                '[' -> depthBracket++
                ']' -> depthBracket = (depthBracket - 1).coerceAtLeast(0)
                '|' -> if (depthAngle == 0 && depthParen == 0 && depthBracket == 0) {
                    raw.substring(start, i).trim().takeIf { it.isNotEmpty() }?.let(result::add)
                    start = i + 1
                }
            }
        }
        raw.substring(start).trim().takeIf { it.isNotEmpty() }?.let(result::add)
        return result.ifEmpty { listOf(raw.trim()) }
    }

    internal fun extractTopLevelGenericArgs(inner: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (i in inner.indices) {
            when (inner[i]) {
                '<' -> depth++
                '>' -> depth = (depth - 1).coerceAtLeast(0)
                ',' -> if (depth == 0) {
                    val part = inner.substring(start, i).trim()
                    if (part.isNotEmpty()) result.add(part)
                    start = i + 1
                }
            }
        }
        val last = inner.substring(start).trim()
        if (last.isNotEmpty()) result.add(last)
        return result
    }

    private fun pluralDepth(type: String): Int {
        var rest = type.trim()
        var depth = 0
        while (rest.endsWith("[]")) {
            depth++
            rest = rest.dropLast(2).trim()
        }
        return depth
    }

    private fun stripLeadingNullable(type: String): String =
        type.trim().removePrefix("?").trim()

    private fun stripSurroundingParens(type: String): String {
        var s = type.trim()
        while (s.startsWith("(") && s.endsWith(")") && wrapsWholeString(s)) {
            s = s.substring(1, s.length - 1).trim()
        }
        return s
    }

    private fun wrapsWholeString(s: String): Boolean {
        var depth = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0 && i != s.lastIndex) return false
                }
            }
        }
        return depth == 0
    }

    private fun stripIncompleteTypeMarkers(type: String): String {
        var s = type.trim()
        while (s.startsWith("#-")) {
            val marker = s.lastIndexOf('∆')
            if (marker <= 2) break
            s = s.substring(2, marker)
        }
        return s
    }

    private fun isArrayKeyword(base: String): Boolean =
        shortName(base).equals("array", ignoreCase = true)

    private fun isListKeyword(base: String): Boolean {
        val short = shortName(base)
        return short.equals("list", ignoreCase = true) || short.equals("non-empty-list", ignoreCase = true)
    }

    private fun isIterableKeyword(base: String): Boolean =
        shortName(base).equals("iterable", ignoreCase = true)

    private fun isTraversable(base: String): Boolean =
        shortName(base).equals("Traversable", ignoreCase = true)

    private fun isSplObjectStorage(base: String): Boolean =
        shortName(base).equals("SplObjectStorage", ignoreCase = true)

    private fun isSetWrapper(base: String): Boolean {
        val fqn = canonicalPhpFqn(base)
        return fqn.equals("Ds\\Set", ignoreCase = true) || shortName(base).equals("Set", ignoreCase = true)
    }

    private fun isKnownListWrapper(base: String): Boolean {
        val fqn = canonicalPhpFqn(base).lowercase()
        return fqn in KNOWN_LIST_WRAPPER_FQNS || shortName(base) in KNOWN_LIST_WRAPPER_NAMES
    }

    private fun isKnownDoctrineOrArrayObject(clazz: PhpClass): Boolean {
        val fqn = clazz.fqn?.let { canonicalPhpFqn(it).lowercase() } ?: return false
        if (fqn in KNOWN_LIST_WRAPPER_FQNS) return true
        if (fqn.endsWith("\\arrayobject") || clazz.name == "ArrayObject") return true
        return false
    }

    /**
     * IteratorAggregate + ArrayAccess + Countable matches typical PHP “array-like” wrappers without
     * treating arbitrary iterable domain classes as collections.
     */
    private fun isPhpCollectionLike(clazz: PhpClass): Boolean {
        if (clazz.isInterface || clazz.isTrait) return false
        if (isSplObjectStorage(clazz.name) || isSetWrapper(clazz.fqn ?: clazz.name)) return false
        when (clazz.name) {
            "ArrayIterator", "ArrayObject" -> return true
            "SplDoublyLinkedList", "SplQueue", "SplStack" -> return true
        }
        val names = collectAllInterfacesAndSelf(clazz).mapNotNull { it.name }.toSet()
        val hasIteratorAggregate = names.contains(ITERATOR_AGGREGATE)
        val hasArrayAccess = names.contains(ARRAY_ACCESS)
        val hasCountable = names.contains(COUNTABLE)
        return hasIteratorAggregate && hasArrayAccess && hasCountable
    }

    private fun collectAllInterfacesAndSelf(phpClass: PhpClass): Set<PhpClass> {
        val out = mutableSetOf<PhpClass>()
        val queue = ArrayDeque<PhpClass>()
        queue.add(phpClass)
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            if (!out.add(c)) continue
            for (iface in c.implementedInterfaces) {
                queue.add(iface)
            }
            c.superClass?.let { queue.add(it) }
        }
        return out
    }

    private fun resolveClass(fqn: String, index: PhpIndex): PhpClass? {
        val normalized = canonicalPhpFqn(fqn)
        if (normalized.isEmpty()) return null
        index.getAnyByFQN(normalized).firstOrNull()?.let { return it }
        index.getAnyByFQN("\\$normalized").firstOrNull()?.let { return it }
        return null
    }

    private fun simplifyNamedType(raw: String): String {
        val base = stripLeadingNullable(raw)
            .substringBefore('|')
            .substringBefore('&')
            .trim()
        if (base.isEmpty()) return "mixed"
        val primitive = primitiveDisplayName(base)
        if (primitive != null) return primitive
        return shortName(base)
    }

    private fun primitiveDisplayName(raw: String): String? {
        val base = canonicalPhpFqn(raw).lowercase()
        return when (base) {
            "mixed" -> "mixed"
            "int", "integer" -> "int"
            "string" -> "string"
            "bool", "boolean", "true", "false" -> "bool"
            "float", "double" -> "float"
            "array" -> "List<mixed>"
            "iterable" -> "List<mixed>"
            "object" -> "object"
            "callable" -> "callable"
            "resource" -> "resource"
            "datetime", "datetimeimmutable", "datetimeinterface" -> "DateTime"
            else -> null
        }
    }

    private fun isPrimitiveOrMixed(raw: String): Boolean =
        primitiveDisplayName(raw) != null || PhpType.isPrimitiveType(raw)

    private fun isNullType(raw: String): Boolean =
        canonicalPhpFqn(raw).equals("null", ignoreCase = true)

    private fun shortName(raw: String): String =
        canonicalPhpFqn(raw).substringAfterLast('\\').substringAfterLast('/')

    private fun canonicalPhpFqn(raw: String): String =
        raw.trim()
            .removePrefix("\\")
            .substringBefore('<')
            .trim()
}
