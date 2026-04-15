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

    fun fieldsForClass(
        php: PhpClass,
        project: Project,
        exportFqns: Set<String>,
        fqnToEntityName: Map<String, String> = emptyMap(),
    ): List<CmlFieldLine> {
        val out = mutableListOf<CmlFieldLine>()
        val index = PhpIndex.getInstance(project)
        for (field in PhpClassFieldCollector.ownAndTraitFields(php)) {
            if (field.isConstant) continue
            if (field.name.startsWith('$')) continue
            val type = PhpFieldEffectiveType.forCmlInfo(field, project)
            val resolved = PhpCollectionCmlType.resolveForCml(type, project, index)
            val ref = PhpCollectionCmlType.referencesExportedModel(type, project, index, exportFqns)
            var cmlType = resolved.type
            val mappedName = resolved.referencedFqns.firstNotNullOfOrNull {
                fqnToEntityName[it] ?: fqnToEntityName["\\$it"]
            }
            if (mappedName != null) {
                cmlType = mapCmlTypeName(cmlType, mappedName)
            }

            val name = escapeKeywordIfNeeded(field.name)
            out.add(
                CmlFieldLine(
                    type = cmlType,
                    name = name,
                    reference = ref,
                ),
            )
        }
        return out
    }

    private fun mapCmlTypeName(type: com.kyzegs.cml.CmlType, newName: String): com.kyzegs.cml.CmlType {
        return when (type) {
            is com.kyzegs.cml.CmlType.Named -> com.kyzegs.cml.CmlType.Named(newName)
            is com.kyzegs.cml.CmlType.ListOf -> com.kyzegs.cml.CmlType.ListOf(mapCmlTypeName(type.element, newName))
            is com.kyzegs.cml.CmlType.SetOf -> com.kyzegs.cml.CmlType.SetOf(mapCmlTypeName(type.element, newName))
            is com.kyzegs.cml.CmlType.Nullable -> com.kyzegs.cml.CmlType.Nullable(mapCmlTypeName(type.inner, newName))
        }
    }

    private fun escapeKeywordIfNeeded(name: String): String = when (name) {
        "type" -> "^type"
        else -> name
    }
}
