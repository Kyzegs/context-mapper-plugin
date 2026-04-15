package com.kyzegs.php

import com.intellij.openapi.progress.ProgressManager
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.PhpClass

internal object PhpClassFieldCollector {

    fun ownAndTraitFields(phpClass: PhpClass): List<Field> {
        val fieldsByName = LinkedHashMap<String, Field>()

        fun addOwnFields(source: PhpClass) {
            for (field in source.ownFields) {
                ProgressManager.checkCanceled()
                fieldsByName.putIfAbsent(field.name, field)
            }
        }

        fun addTraitFields(source: PhpClass, visited: MutableSet<String>) {
            for (trait in source.traits) {
                ProgressManager.checkCanceled()
                val key = trait.fqn ?: trait.name
                if (!visited.add(key)) continue
                addOwnFields(trait)
                addTraitFields(trait, visited)
            }
        }

        addOwnFields(phpClass)
        addTraitFields(phpClass, mutableSetOf())
        return fieldsByName.values.toList()
    }
}
