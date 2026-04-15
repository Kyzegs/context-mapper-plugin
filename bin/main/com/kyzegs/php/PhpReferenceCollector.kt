package com.kyzegs.php

import com.intellij.psi.util.PsiTreeUtil
import com.intellij.openapi.project.Project
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.PhpFile
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.Parameter
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.PhpUse
import com.jetbrains.php.lang.psi.resolve.types.PhpType

internal object PhpReferenceCollector {

    fun referencedPhpClasses(phpClass: PhpClass, project: Project): Set<PhpClass> {
        val out = LinkedHashSet<PhpClass>()
        phpClass.superClass?.let { addIfRelevant(it, out) }
        for (iface in phpClass.implementedInterfaces) {
            addIfRelevant(iface, out)
        }

        val file = phpClass.containingFile as? PhpFile ?: return out
        for (use in PsiTreeUtil.collectElementsOfType(file, PhpUse::class.java)) {
            if (use.isTraitImport || use.isOfConst || use.isOfFunction) continue
            val ref = use.targetReference ?: continue
            val resolved = ref.resolve() as? PhpClass ?: continue
            addIfRelevant(resolved, out)
        }

        for (field in PhpClassFieldCollector.ownAndTraitFields(phpClass)) {
            addFromEffectiveFieldType(PhpFieldEffectiveType.forCmlInfo(field, project), project, out)
        }

        for (method in phpClass.ownMethods) {
            addFromPhpType(method.type, project, out)
            for (parameter in method.parameters) {
                addFromPhpType(parameter.type, project, out)
            }
        }

        return out
    }

    private fun addIfRelevant(clazz: PhpClass, sink: MutableSet<PhpClass>) {
        if (clazz.isTrait || clazz.isAnonymous) return
        sink.add(clazz)
    }

    @Suppress("UnstableApiUsage")
    private fun addFromPhpType(
        type: PhpType,
        project: Project,
        sink: MutableSet<PhpClass>,
    ) {
        val index = PhpIndex.getInstance(project)
        PhpCollectionCmlType.referencedPhpClasses(PhpFieldEffectiveType.EffectiveType(type), project, index).forEach {
            addIfRelevant(it, sink)
        }
        val global = type.global(project)
        global
            .filterUnknown()
            .filterMixed()
            .filterPrimitives()
            .filterNull()
            .getTypesWithParametrisedParts()
            .forEach { sig ->
                resolveClassFromSignature(sig, index)?.let { addIfRelevant(it, sink) }
            }
    }

    private fun addFromEffectiveFieldType(
        type: PhpFieldEffectiveType.EffectiveType,
        project: Project,
        sink: MutableSet<PhpClass>,
    ) {
        val index = PhpIndex.getInstance(project)
        PhpCollectionCmlType.referencedPhpClasses(type, project, index).forEach {
            addIfRelevant(it, sink)
        }
        addFromPhpType(type.type, project, sink)
    }

    private fun resolveClassFromSignature(sig: String, index: PhpIndex): PhpClass? {
        if (sig.isBlank()) return null
        var s = sig.trim()
        if (s.startsWith("?")) s = s.substring(1)
        val base = s.substringBefore('|').substringBefore('&').substringBefore('<').trim()
        if (base.isEmpty()) return null
        if (PhpType.isPrimitiveType(base)) return null

        index.getAnyByFQN(base).firstOrNull()?.let { return it }
        if (!base.startsWith('\\')) {
            index.getAnyByFQN("\\$base").firstOrNull()?.let { return it }
        }
        return null
    }
}
