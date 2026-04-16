package com.kyzegs.cml

import kotlin.test.Test
import kotlin.test.assertTrue

class CmlWriterTest {

    @Test
    fun renderContainsBoundedContextAndContextMap() {
        val doc = CmlDocument(
            boundedContexts = listOf(
                CmlBoundedContext(
                    name = "Orders",
                    aggregates = listOf(
                        CmlAggregate(
                            name = "OrderAgg",
                            entities = listOf(
                                CmlEntity(
                                    name = "Order",
                                    aggregateRoot = true,
                                    domainKind = CmlDomainKind.ENTITY,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            relationships = listOf(
                CmlRelationship(customerContext = "Ui", supplierContext = "Orders", name = "Rel_Ui_Orders_1"),
            ),
        )
        val text = CmlWriter.render(doc)
        assertTrue(text.contains("BoundedContext Orders"))
        assertTrue(text.contains("ContextMap"))
        assertTrue(text.contains("contains Orders"))
        assertTrue(text.contains("Ui [C]<-[S] Orders"))
        assertTrue(text.contains("Entity Order"))
        assertTrue(text.contains("aggregateRoot"))
    }

    @Test
    fun renderMultiEntityAggregate() {
        val doc = CmlDocument(
            boundedContexts = listOf(
                CmlBoundedContext(
                    name = "Authentication",
                    aggregates = listOf(
                        CmlAggregate(
                            name = "AuthenticationSession",
                            entities = listOf(
                                CmlEntity(
                                    name = "Token",
                                    aggregateRoot = false,
                                    domainKind = CmlDomainKind.ENTITY,
                                ),
                                CmlEntity(
                                    name = "AuthenticationSession",
                                    aggregateRoot = true,
                                    domainKind = CmlDomainKind.ENTITY,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            relationships = emptyList(),
        )
        val text = CmlWriter.render(doc)
        assertTrue(text.contains("Aggregate AuthenticationSession"))
        assertTrue(text.contains("Entity AuthenticationSession"))
        assertTrue(text.contains("Entity Token"))
    }

    @Test
    fun renderCollectionReferencesWithoutNullableSyntax() {
        val doc = CmlDocument(
            boundedContexts = listOf(
                CmlBoundedContext(
                    name = "Orders",
                    aggregates = listOf(
                        CmlAggregate(
                            name = "OrderAgg",
                            entities = listOf(
                                CmlEntity(
                                    name = "Order",
                                    aggregateRoot = true,
                                    domainKind = CmlDomainKind.ENTITY,
                                    fields = listOf(
                                        CmlFieldLine(
                                            type = CmlType.ListOf(CmlType.Named("Address")),
                                            name = "addresses",
                                            reference = true,
                                        ),
                                        CmlFieldLine(
                                            type = CmlType.SetOf(CmlType.Named("Tag")),
                                            name = "tags",
                                            reference = true,
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            relationships = emptyList(),
        )
        val text = CmlWriter.render(doc)
        assertTrue(text.contains("- List<Address> addresses"))
        assertTrue(text.contains("- Set<Tag> tags"))
        assertTrue(!text.contains(" nullable"))
    }

    @Test
    fun renderNullableFieldWithCmlNullableModifier() {
        val doc = CmlDocument(
            boundedContexts = listOf(
                CmlBoundedContext(
                    name = "Orders",
                    aggregates = listOf(
                        CmlAggregate(
                            name = "OrderAgg",
                            entities = listOf(
                                CmlEntity(
                                    name = "Order",
                                    aggregateRoot = true,
                                    domainKind = CmlDomainKind.ENTITY,
                                    fields = listOf(
                                        CmlFieldLine(
                                            type = CmlType.Nullable(CmlType.Named("string")),
                                            name = "name",
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            relationships = emptyList(),
        )
        val text = CmlWriter.render(doc)
        assertTrue(text.contains("string name nullable"))
    }

    @Test
    fun skipsBlankFieldNames() {
        val doc = CmlDocument(
            boundedContexts = listOf(
                CmlBoundedContext(
                    name = "Orders",
                    aggregates = listOf(
                        CmlAggregate(
                            name = "OrderAgg",
                            entities = listOf(
                                CmlEntity(
                                    name = "Order",
                                    aggregateRoot = true,
                                    domainKind = CmlDomainKind.ENTITY,
                                    fields = listOf(
                                        CmlFieldLine(
                                            type = CmlType.Named("Customer"),
                                            name = "",
                                            reference = true,
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            relationships = emptyList(),
        )

        val text = CmlWriter.render(doc)

        assertTrue(!text.contains("- Customer"))
    }

    @Test
    fun escapesCmlKeywordFieldNames() {
        val doc = CmlDocument(
            boundedContexts = listOf(
                CmlBoundedContext(
                    name = "Orders",
                    aggregates = listOf(
                        CmlAggregate(
                            name = "OrderAgg",
                            entities = listOf(
                                CmlEntity(
                                    name = "Order",
                                    aggregateRoot = true,
                                    domainKind = CmlDomainKind.ENTITY,
                                    fields = listOf(
                                        CmlFieldLine(
                                            type = CmlType.Named("String"),
                                            name = "description",
                                        ),
                                        CmlFieldLine(
                                            type = CmlType.Named("String"),
                                            name = "type",
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            relationships = emptyList(),
        )

        val text = CmlWriter.render(doc)

        assertTrue(text.contains("String ^description"))
        assertTrue(text.contains("String ^type"))
    }
}
