package com.kyzegs.cml

data class CmlAggregate(
    val name: String,
    val entities: List<CmlEntity>,
) {
    init {
        require(entities.any { it.aggregateRoot }) { "Aggregate must declare exactly one root entity" }
        require(entities.count { it.aggregateRoot } == 1) { "Aggregate must have a single aggregateRoot entity" }
        val root = entities.single { it.aggregateRoot }
        require(root.domainKind == CmlDomainKind.ENTITY) { "Aggregate root must be an Entity, not ValueObject or enum" }
    }
}

data class CmlBoundedContext(
    val name: String,
    val aggregates: List<CmlAggregate>,
)

data class CmlRelationship(
    /** Downstream (customer) context name — depends on supplier. */
    val customerContext: String,
    /** Upstream (supplier) context name — provides types. */
    val supplierContext: String,
    val name: String,
)

data class CmlDocument(
    val boundedContexts: List<CmlBoundedContext>,
    val relationships: List<CmlRelationship>,
)
