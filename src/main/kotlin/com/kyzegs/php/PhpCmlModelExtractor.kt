package com.kyzegs.php

import com.intellij.openapi.project.Project
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpEnumCase
import com.kyzegs.cml.CmlDomainKind
import com.kyzegs.cml.CmlFieldLine

/**
 * Derives CML-oriented field lists and classification from PHP PSI (best-effort; refine in workshops).
 */
internal object PhpCmlModelExtractor {

    fun domainKind(php: PhpClass, relativePathUnix: String): CmlDomainKind {
        if (php.isEnum) return CmlDomainKind.ENUM
        val pathLower = relativePathUnix.replace('\\', '/').lowercase()
        if (pathLower.contains("/valueobject/") || pathLower.contains("/valueobjects/") ||
            pathLower.contains("valueobject\\")
        ) {
            return CmlDomainKind.VALUE_OBJECT
        }
        if (php.name.endsWith("ValueObject", ignoreCase = true)) {
            return CmlDomainKind.VALUE_OBJECT
        }
        return CmlDomainKind.ENTITY
    }

    fun enumCaseNames(php: PhpClass): List<String> {
        if (!php.isEnum) return emptyList()
        val cases = PsiTreeUtil.collectElementsOfType(php, PhpEnumCase::class.java)
        return cases.map { it.name }.distinct()
    }

    /**
     * [exportFqns] used to decide whether a class-typed reference uses `- Type` prefix.
     */
    fun fieldsForClass(php: PhpClass, project: Project, exportFqns: Set<String>): List<CmlFieldLine> {
        val out = mutableListOf<CmlFieldLine>()
        val index = PhpIndex.getInstance(project)
        for (field in php.ownFields) {
            if (field.isConstant) continue
            if (field.name.startsWith('$')) continue
            val type = PhpFieldEffectiveType.forCmlInfo(field, project)
            val resolved = PhpCollectionCmlType.resolveForCml(type, project, index)
            val ref = PhpCollectionCmlType.referencesExportedModel(type, project, index, exportFqns)
            val name = escapeKeywordIfNeeded(field.name)
            out.add(
                CmlFieldLine(
                    type = resolved.type,
                    name = name,
                    reference = ref,
                ),
            )
        }
        return out
    }

    private fun escapeKeywordIfNeeded(name: String): String = when (name) {
        "type" -> "^type"
        else -> name
    }
}
