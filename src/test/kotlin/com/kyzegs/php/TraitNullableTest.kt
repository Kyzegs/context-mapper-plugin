package com.kyzegs.php

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.kyzegs.core.*
import com.kyzegs.settings.PhpContextMapperSettings
import kotlin.test.assertEquals

class TraitNullableTest : BasePlatformTestCase() {
    fun testTraitNullable() {
        myFixture.addFileToProject(
            "src/Entity.php",
            """
            <?php
            namespace App;
            trait HasName {
                public ?string ${'$'}name;
                public ?int ${'$'}age;
                /** @var string|null */
                public ${'$'}doc;
            }
            class Entity {
                use HasName;
                public ?string ${'$'}valid;
            }
            """.trimIndent(),
        )

        val root = myFixture.findFileInTempDir("src")
        val scan = ScanParameters(
            dddPathPrefixes = emptyList(),
            groupingStrategy = BoundedContextGroupingStrategy.SINGLE_CONTEXT,
            namespaceGroupingDepth = 1,
        )
        val collected = ContextMapScan.collectPhpClasses(project, listOf(root), PhpContextMapperSettings.getInstance(), scan)
        val php = collected.values.find { it.name == "Entity" }!!
        val fields = PhpCmlModelExtractor.fieldsForClass(php, project, emptySet())

        assertEquals(
            mapOf(
                "valid" to "string?",
                "name" to "string?",
                "doc" to "string?",
                "age" to "int?",
            ),
            fields.associate { it.name to it.typeDisplay },
        )
    }
}
