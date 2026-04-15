package com.kyzegs.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.kyzegs.core.BoundedContextGrouper
import com.kyzegs.core.BoundedContextGroupingStrategy
import com.kyzegs.core.CmlClassKindOverride
import com.kyzegs.core.PrefixNamingMode
import com.kyzegs.settings.PhpContextMapperSettings
import kotlin.test.assertTrue

class ContextMapGenerationFixtureTest : BasePlatformTestCase() {

    fun testGeneratesDocumentWithAggregateMembersEnumAndTypedCollection() {
        myFixture.addFileToProject(
            "src/Orders/Order.php",
            """
            <?php
            namespace App\Orders;
            class Order {
                /** @var list<\App\Orders\LineItem> */
                private array ${'$'}items;
            }
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "src/Orders/LineItem.php",
            """
            <?php
            namespace App\Orders;
            class LineItem {
                private string ${'$'}sku;
            }
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "src/Orders/Status.php",
            """
            <?php
            namespace App\Orders;
            enum Status {
                case Paid;
                case Cancelled;
            }
            """.trimIndent(),
        )

        val root = myFixture.findFileInTempDir("src")
        val settings = PhpContextMapperSettings.getInstance()
        val state = settings.state
        val previous = listOf(
            state.includedFolderSegmentsText,
            state.excludedFolderSegmentsText,
            state.includedPathGlobsText,
            state.excludedPathGlobsText,
            state.includeFqnRegex,
            state.excludeFqnRegex,
        )
        try {
            state.includedFolderSegmentsText = ""
            state.excludedFolderSegmentsText = ""
            state.includedPathGlobsText = ""
            state.excludedPathGlobsText = ""
            state.includeFqnRegex = ""
            state.excludeFqnRegex = ""

            val scan = ScanParameters(
                dddPathPrefixes = emptyList(),
                groupingStrategy = BoundedContextGroupingStrategy.SINGLE_CONTEXT,
                namespaceGroupingDepth = 1,
            )
            val collected = ContextMapScan.collectPhpClasses(project, listOf(root), settings, scan)
            val rows = ContextMapScan.buildScannedRows(collected, listOf(root), scan)
            val orderFqn = rows.single { it.simpleName == "Order" }.fqn
            val classIncluded = rows.associate { it.fqn to true }

            val choices = ContextMapGenerationChoices(
                bcIncluded = mapOf(BoundedContextGrouper.SINGLE_CONTEXT_KEY to true),
                bcDisplayName = mapOf(BoundedContextGrouper.SINGLE_CONTEXT_KEY to "Orders"),
                classIncluded = classIncluded,
                aggregateRoot = rows.associate { it.fqn to (it.fqn == orderFqn) },
                entityParentRootFqn = rows
                    .filter { it.fqn != orderFqn }
                    .associate { it.fqn to orderFqn },
                inferRelationships = true,
                prefixNamingMode = PrefixNamingMode.NONE,
            )

            val cml = ContextMapCmlBuilder.buildCmlText(project, listOf(root), settings, scan, choices)

            assertTrue(cml.contains("BoundedContext Orders"))
            assertTrue(cml.contains("Aggregate Order"))
            assertTrue(cml.contains("Entity Order"))
            assertTrue(cml.contains("- List<LineItem> items"))
            assertTrue(cml.contains("enum Status"))
            assertTrue(cml.contains("Paid"))
        } finally {
            state.includedFolderSegmentsText = previous[0]
            state.excludedFolderSegmentsText = previous[1]
            state.includedPathGlobsText = previous[2]
            state.excludedPathGlobsText = previous[3]
            state.includeFqnRegex = previous[4]
            state.excludeFqnRegex = previous[5]
        }
    }

    fun testChoiceCanRenderClassAsValueObject() {
        myFixture.addFileToProject(
            "src/Orders/Order.php",
            """
            <?php
            namespace App\Orders;
            class Order {}
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "src/Orders/Money.php",
            """
            <?php
            namespace App\Orders;
            class Money {
                private int ${'$'}amount;
            }
            """.trimIndent(),
        )

        val cml = withCleanFilters {
            val root = myFixture.findFileInTempDir("src")
            val settings = PhpContextMapperSettings.getInstance()
            val scan = singleContextScan()
            val collected = ContextMapScan.collectPhpClasses(project, listOf(root), settings, scan)
            val rows = ContextMapScan.buildScannedRows(collected, listOf(root), scan)
            val orderFqn = rows.single { it.simpleName == "Order" }.fqn
            val moneyFqn = rows.single { it.simpleName == "Money" }.fqn

            ContextMapCmlBuilder.buildCmlText(
                project,
                listOf(root),
                settings,
                scan,
                baseChoices(rows, orderFqn).copy(
                    aggregateRoot = rows.associate { it.fqn to (it.fqn == orderFqn || it.fqn == moneyFqn) },
                    entityParentRootFqn = mapOf(moneyFqn to orderFqn),
                    kindOverride = mapOf(moneyFqn to CmlClassKindOverride.VALUE_OBJECT),
                ),
            )
        }

        assertTrue(cml.contains("ValueObject Money"))
        assertTrue(!cml.contains("Entity Money"))
    }

    fun testNamePrefixChangesAggregateAndTypeNames() {
        myFixture.addFileToProject(
            "src/Orders/Order.php",
            """
            <?php
            namespace App\Orders;
            class Order {}
            """.trimIndent(),
        )

        val cml = withCleanFilters {
            val root = myFixture.findFileInTempDir("src")
            val settings = PhpContextMapperSettings.getInstance()
            val scan = singleContextScan()
            val collected = ContextMapScan.collectPhpClasses(project, listOf(root), settings, scan)
            val rows = ContextMapScan.buildScannedRows(collected, listOf(root), scan)
            val orderFqn = rows.single { it.simpleName == "Order" }.fqn

            ContextMapCmlBuilder.buildCmlText(
                project,
                listOf(root),
                settings,
                scan,
                baseChoices(rows, orderFqn).copy(
                    namePrefix = mapOf(orderFqn to "Write"),
                ),
            )
        }

        assertTrue(cml.contains("Aggregate WriteOrder"))
        assertTrue(cml.contains("Entity WriteOrder"))
    }

    fun testTraitFieldsAreIncludedAndClassFieldsWin() {
        myFixture.addFileToProject(
            "src/Orders/Order.php",
            """
            <?php
            namespace App\Orders;
            trait HasItems {
                /** @var list<\App\Orders\LineItem> */
                private array ${'$'}items;
                private string ${'$'}status;
            }
            class Order {
                use HasItems;
                private int ${'$'}status;
            }
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "src/Orders/LineItem.php",
            """
            <?php
            namespace App\Orders;
            class LineItem {}
            """.trimIndent(),
        )

        val cml = withCleanFilters {
            val root = myFixture.findFileInTempDir("src")
            val settings = PhpContextMapperSettings.getInstance()
            val scan = singleContextScan()
            val collected = ContextMapScan.collectPhpClasses(project, listOf(root), settings, scan)
            val rows = ContextMapScan.buildScannedRows(collected, listOf(root), scan)
            val orderFqn = rows.single { it.simpleName == "Order" }.fqn

            ContextMapCmlBuilder.buildCmlText(
                project,
                listOf(root),
                settings,
                scan,
                baseChoices(rows, orderFqn),
            )
        }

        assertTrue(cml.contains("- List<LineItem> items"))
        assertTrue(cml.contains("int status"))
        assertTrue(!cml.contains("string status"))
    }

    fun testTraitFieldReferencesAreUsedForRelationships() {
        myFixture.addFileToProject(
            "src/Orders/Order.php",
            """
            <?php
            namespace App\Orders;
            trait HasCustomer {
                /** @var \App\Customers\Customer */
                private ${'$'}customer;
            }
            class Order {
                use HasCustomer;
            }
            """.trimIndent(),
        )
        myFixture.addFileToProject(
            "src/Customers/Customer.php",
            """
            <?php
            namespace App\Customers;
            class Customer {}
            """.trimIndent(),
        )

        val cml = withCleanFilters {
            val root = myFixture.findFileInTempDir("src")
            val settings = PhpContextMapperSettings.getInstance()
            val scan = ScanParameters(
                dddPathPrefixes = emptyList(),
                groupingStrategy = BoundedContextGroupingStrategy.PER_NAMESPACE_SEGMENT,
                namespaceGroupingDepth = 2,
            )
            val collected = ContextMapScan.collectPhpClasses(project, listOf(root), settings, scan)
            val rows = ContextMapScan.buildScannedRows(collected, listOf(root), scan)

            ContextMapCmlBuilder.buildCmlText(
                project,
                listOf(root),
                settings,
                scan,
                ContextMapGenerationChoices(
                    bcIncluded = rows.map { it.rawBoundedContextKey }.distinct().associateWith { true },
                    bcDisplayName = rows.map { it.rawBoundedContextKey }.distinct().associateWith { it },
                    classIncluded = rows.associate { it.fqn to true },
                    aggregateRoot = rows.associate { it.fqn to true },
                    entityParentRootFqn = emptyMap(),
                    inferRelationships = true,
                    prefixNamingMode = PrefixNamingMode.NONE,
                ),
            )
        }

        assertTrue(cml.contains("App_Orders [C]<-[S] App_Customers"))
    }

    private fun singleContextScan(): ScanParameters =
        ScanParameters(
            dddPathPrefixes = emptyList(),
            groupingStrategy = BoundedContextGroupingStrategy.SINGLE_CONTEXT,
            namespaceGroupingDepth = 1,
        )

    private fun baseChoices(rows: List<ScannedClassRow>, rootFqn: String): ContextMapGenerationChoices =
        ContextMapGenerationChoices(
            bcIncluded = mapOf(BoundedContextGrouper.SINGLE_CONTEXT_KEY to true),
            bcDisplayName = mapOf(BoundedContextGrouper.SINGLE_CONTEXT_KEY to "Orders"),
            classIncluded = rows.associate { it.fqn to true },
            aggregateRoot = rows.associate { it.fqn to (it.fqn == rootFqn) },
            entityParentRootFqn = rows
                .filter { it.fqn != rootFqn }
                .associate { it.fqn to rootFqn },
            inferRelationships = true,
            prefixNamingMode = PrefixNamingMode.NONE,
        )

    private fun <T> withCleanFilters(block: () -> T): T {
        val state = PhpContextMapperSettings.getInstance().state
        val previous = listOf(
            state.includedFolderSegmentsText,
            state.excludedFolderSegmentsText,
            state.includedPathGlobsText,
            state.excludedPathGlobsText,
            state.includeFqnRegex,
            state.excludeFqnRegex,
        )
        return try {
            state.includedFolderSegmentsText = ""
            state.excludedFolderSegmentsText = ""
            state.includedPathGlobsText = ""
            state.excludedPathGlobsText = ""
            state.includeFqnRegex = ""
            state.excludeFqnRegex = ""
            block()
        } finally {
            state.includedFolderSegmentsText = previous[0]
            state.excludedFolderSegmentsText = previous[1]
            state.includedPathGlobsText = previous[2]
            state.excludedPathGlobsText = previous[3]
            state.includeFqnRegex = previous[4]
            state.excludeFqnRegex = previous[5]
        }
    }
}
