package com.kyzegs.php

import com.intellij.openapi.project.Project
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.impl.FieldImpl
import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * Chooses a [PhpType] for CML: merges declared type, [FieldImpl.getDocType], and `@var` /
 * `@phpstan-var` from PHPDoc PSI ([PhpFieldDocCommentParser]) when the IDE leaves [Field.getType]
 * or doc type as `mixed`.
 */
internal object PhpFieldEffectiveType {

    data class EffectiveType(
        val type: PhpType,
        val rawSignatures: List<String> = emptyList(),
        val nullable: Boolean = false,
    )

    fun forCml(field: Field, project: Project): PhpType {
        return forCmlInfo(field, project).type
    }

    fun forCmlInfo(field: Field, project: Project): EffectiveType {
        val merged = field.type
        val declared = (field as? FieldImpl)?.declaredType ?: merged
        val fromPhpDocApi = FieldImpl.getDocType(field)
        val fromPhpDocPsi = PhpFieldDocCommentParser.parseVarType(field, project)

        val candidates = listOf(
            Candidate(
                type = fromPhpDocPsi?.phpType,
                rawSignatures = listOfNotNull(fromPhpDocPsi?.rawTypeText),
            ),
            Candidate(type = fromPhpDocApi),
            Candidate(type = declared),
            Candidate(type = merged),
        ).filter { it.type != null }

        val selected = candidates
            .distinctBy { candidateKey(it, project) }
            .maxByOrNull { scoreCandidate(it, project) }
            ?: Candidate(type = merged)

        return EffectiveType(
            type = selected.type ?: merged,
            rawSignatures = collectRawSignatures(selected, project),
            nullable = isNullableField(field, selected, project),
        )
    }

    private data class Candidate(
        val type: PhpType?,
        val rawSignatures: List<String> = emptyList(),
    )

    private fun candidateKey(candidate: Candidate, project: Project): String =
        collectRawSignatures(candidate, project).joinToString("|")

    private fun scoreCandidate(candidate: Candidate, project: Project): Int =
        collectRawSignatures(candidate, project)
            .maxOfOrNull { scoreTypeString(it) }
            ?: -1000

    private fun collectRawSignatures(candidate: Candidate, project: Project): List<String> {
        val out = linkedSetOf<String>()
        candidate.rawSignatures
            .map { it.trim() }
            .filterTo(out) { it.isNotEmpty() }

        val type = candidate.type ?: return out.toList()
        type.getTypesWithParametrisedParts()
            .map { it.trim() }
            .filterTo(out) { it.isNotEmpty() }
        type.global(project).getTypesWithParametrisedParts()
            .map { it.trim() }
            .filterTo(out) { it.isNotEmpty() }
        return out.toList()
    }

    private fun isNullableField(field: Field, candidate: Candidate, project: Project): Boolean {
        val beforeName = field.text.substringBefore("\$${field.name}", field.text.substringBefore(field.name))
        if (beforeName.contains('?')) return true
        return collectRawSignatures(candidate, project).any { hasTopLevelNull(it) || it.trimStart().startsWith("?") }
    }

    private fun hasTopLevelNull(raw: String): Boolean {
        var depthAngle = 0
        var depthParen = 0
        var depthBracket = 0
        var start = 0
        fun partIsNull(end: Int): Boolean =
            raw.substring(start, end).trim().trimStart('\\').equals("null", ignoreCase = true)

        for (i in raw.indices) {
            when (raw[i]) {
                '<' -> depthAngle++
                '>' -> depthAngle = (depthAngle - 1).coerceAtLeast(0)
                '(' -> depthParen++
                ')' -> depthParen = (depthParen - 1).coerceAtLeast(0)
                '[' -> depthBracket++
                ']' -> depthBracket = (depthBracket - 1).coerceAtLeast(0)
                '|' -> if (depthAngle == 0 && depthParen == 0 && depthBracket == 0) {
                    if (partIsNull(i)) return true
                    start = i + 1
                }
            }
        }
        return partIsNull(raw.length)
    }

    /**
     * Higher score = more specific for CML (generics, no bare mixed).
     */
    internal fun scoreTypeString(s: String): Int {
        val normalized = s.trim().removePrefix("\\")
        if (normalized.isEmpty()) return -1000
        var score = 0
        score += (normalized.length / 4).coerceAtMost(80)
        if (normalized == "mixed") return -500
        if (normalized.contains("mixed")) score -= 40
        if (normalized.contains('<')) score += 60
        if (PhpType.hasParameterizedPart(normalized)) score += 40
        if (normalized.endsWith("[]")) score += 30
        if (normalized.contains("Collection") ||
            normalized.contains("ArrayCollection") ||
            normalized.contains("iterable") ||
            normalized.startsWith("array") ||
            normalized.startsWith("list") ||
            normalized.startsWith("non-empty-list")
        ) {
            score += 20
        }
        return score
    }

    /**
     * Pure string heuristic: when PHPDoc carries generics (or a type where code has none), use doc.
     * Exposed for unit tests.
     */
    internal fun shouldPreferPhpDocOverDeclared(declaredStr: String, docStr: String): Boolean {
        if (docStr.isEmpty() || docStr == "mixed") return false
        if (docStr == declaredStr) return false

        val declaredHasParams = PhpType.hasParameterizedPart(declaredStr)
        val docHasParams = PhpType.hasParameterizedPart(docStr)

        if (docHasParams && !declaredHasParams) return true
        if (docStr.contains('<') && !declaredStr.contains('<')) return true

        val declaredBare = declaredStr.isEmpty() || declaredStr == "mixed"
        if (declaredBare && docStr.isNotEmpty() && docStr != "mixed") return true

        val docRoot = docStr.substringBefore('<').substringAfterLast('\\').substringAfterLast('/')
        val decRoot = declaredStr.substringBefore('<').substringAfterLast('\\').substringAfterLast('/')
        if (docHasParams && decRoot.isNotEmpty() && docRoot.equals(decRoot, ignoreCase = true) &&
            docStr.contains('<') && !declaredStr.contains('<')
        ) {
            return true
        }
        return false
    }
}
