package com.kyzegs.cml

sealed interface CmlType {
    fun render(): String

    data class Named(val name: String) : CmlType {
        override fun render(): String = name
    }

    data class ListOf(val element: CmlType) : CmlType {
        override fun render(): String = "List<${element.render()}>"
    }

    data class SetOf(val element: CmlType) : CmlType {
        override fun render(): String = "Set<${element.render()}>"
    }

    data class Nullable(val inner: CmlType) : CmlType {
        override fun render(): String = "${inner.render()}?"
    }
}
