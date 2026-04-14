package com.kyzegs.cml

data class CmlEntity(
    val name: String,
    val aggregateRoot: Boolean,
    val domainKind: CmlDomainKind = CmlDomainKind.ENTITY,
    val fields: List<CmlFieldLine> = emptyList(),
    val enumValues: List<String> = emptyList(),
    val abstract: Boolean = false,
    /** Super class in this aggregate only (`… extends @Name`); omitted if the PHP parent is outside the export or a framework marker. */
    val extendsRefName: String? = null,
)
