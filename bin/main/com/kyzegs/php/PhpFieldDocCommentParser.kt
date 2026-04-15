package com.kyzegs.php

import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiWhiteSpace
import com.jetbrains.php.lang.documentation.phpdoc.psi.PhpDocComment
import com.jetbrains.php.lang.documentation.phpdoc.psi.tags.PhpDocParamTag
import com.jetbrains.php.lang.documentation.phpdoc.psi.tags.PhpDocPropertyTag
import com.jetbrains.php.lang.documentation.phpdoc.psi.tags.PhpDocTag
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.Parameter
import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * Reads `@var` / `@phpstan-var` from PHPDoc using PhpStorm’s structured [PhpDocComment] PSI (not raw text).
 * Resolution order:
 * - the field’s PHPDoc block when present on the member,
 * - the **constructor parameter** (PHP 8 promoted properties — field doc is often null),
 * - the **Psi sibling** [PhpDocComment] immediately above the field.
 */
internal object PhpFieldDocCommentParser {

    data class ParsedVarType(
        val phpType: PhpType,
        val rawTypeText: String?,
    )

    fun parseVarPhpType(field: Field, project: Project): PhpType? {
        return parseVarType(field, project)?.phpType
    }

    fun parseVarType(field: Field, project: Project): ParsedVarType? {
        val doc = resolvePhpDocComment(field) ?: return null
        val tags = collectVarTags(doc)
        if (tags.isEmpty()) return null

        val fieldName = field.name.removePrefix("$")
        val tag = selectVarTag(tags, fieldName) ?: return null

        val t = tag.type.global(project)
        if (t.isEmpty) return null
        return ParsedVarType(t, extractLeadingType(tag.tagValue))
    }

    private fun collectVarTags(doc: PhpDocComment): List<PhpDocTag> {
        val vars = doc.getTagElementsByName("var").toList()
        val stan = doc.getTagElementsByName("phpstan-var").toList()
        return vars + stan
    }

    private fun selectVarTag(tags: List<PhpDocTag>, fieldName: String): PhpDocTag? {
        val named = tags.firstOrNull { matchesField(it, fieldName) }
        if (named != null) return named
        if (tags.size == 1) return tags.first()
        return null
    }

    private fun matchesField(tag: PhpDocTag, fieldName: String): Boolean {
        when (tag) {
            is PhpDocParamTag -> {
                val vn = tag.varName?.removePrefix("$")?.trim()
                if (vn != null && vn.equals(fieldName, ignoreCase = true)) return true
            }
            is PhpDocPropertyTag -> {
                val prop = tag.property
                if (prop != null && prop.name.removePrefix("$").equals(fieldName, ignoreCase = true)) {
                    return true
                }
            }
        }
        val value = tag.tagValue
        if (value.contains("\$$fieldName")) return true
        return false
    }

    private fun resolvePhpDocComment(field: Field): PhpDocComment? {
        (field.docComment as? PhpDocComment)?.let { return it }

        findPromotedConstructorParameterDocComment(field)?.let { return it }

        var el: PsiElement? = field.prevSibling
        while (el is PsiWhiteSpace) {
            el = el.prevSibling
        }
        return el as? PhpDocComment
    }

    /**
     * Promoted properties usually carry `@var` on the **parameter** inside `__construct`, not on [Field].
     * The comment may be on [Parameter.docComment] or the **Psi sibling** immediately before the parameter.
     */
    private fun findPromotedConstructorParameterDocComment(field: Field): PhpDocComment? {
        val cls = field.containingClass ?: return null
        val ctor = cls.ownMethods.firstOrNull { it.name == "__construct" } ?: return null
        val want = field.name.removePrefix("$")
        val param: Parameter = ctor.parameters.firstOrNull { p ->
            p.name.removePrefix("$").equals(want, ignoreCase = true)
        } ?: return null

        (param.docComment as? PhpDocComment)?.let { return it }

        var el: PsiElement? = param.prevSibling
        while (el is PsiWhiteSpace) {
            el = el.prevSibling
        }
        return el as? PhpDocComment
    }

    /**
     * Strips nullable-union `null` and leading `?` from a type string (e.g. for display or legacy paths).
     */
    internal fun normalizeTypeString(type: String): String {
        return type
            .replace(Regex("""\bnull\|"""), "")
            .replace(Regex("""\|null\b"""), "")
            .removePrefix("?")
            .trim()
    }

    internal fun extractLeadingType(tagValue: String): String? {
        val value = tagValue.trim()
        if (value.isEmpty()) return null

        var depthAngle = 0
        var depthParen = 0
        var depthBracket = 0
        var seen = false
        for (i in value.indices) {
            val ch = value[i]
            when (ch) {
                '<' -> depthAngle++
                '>' -> depthAngle = (depthAngle - 1).coerceAtLeast(0)
                '(' -> depthParen++
                ')' -> depthParen = (depthParen - 1).coerceAtLeast(0)
                '[' -> depthBracket++
                ']' -> depthBracket = (depthBracket - 1).coerceAtLeast(0)
            }

            if (!ch.isWhitespace()) {
                seen = true
                continue
            }

            if (seen && depthAngle == 0 && depthParen == 0 && depthBracket == 0) {
                return value.substring(0, i).trim().ifEmpty { null }
            }
        }
        return value.ifEmpty { null }
    }
}
