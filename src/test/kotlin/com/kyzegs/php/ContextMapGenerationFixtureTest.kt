package com.kyzegs.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.kyzegs.core.BoundedContextGrouper
import com.kyzegs.core.BoundedContextGroupingStrategy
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
}
