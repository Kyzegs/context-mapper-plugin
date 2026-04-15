package com.kyzegs.php

import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.jetbrains.php.PhpIndex
import com.jetbrains.php.lang.psi.elements.Field
import com.jetbrains.php.lang.psi.elements.PhpClass
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhpFieldTypeFixtureTest : BasePlatformTestCase() {

    fun testFieldPhpDocArrayGenericWinsOverDeclaredArray() {
        val field = fieldNamed(
            "Order.php",
            """
            <?php
            namespace App;
            class Charge {}
            class Order {
                /** @var array<int, \App\Charge> */
                private array ${'$'}charges;
            }
            """.trimIndent(),
            "charges",
        )

        assertEquals("List<Charge>", cmlType(field))
    }

    fun testPromotedConstructorPropertyPhpDocIsRead() {
        val field = fieldNamed(
            "Order.php",
            """
            <?php
            namespace App;
            class Charge {}
            class Order {
                public function __construct(
                    /** @var list<\App\Charge> */
                    private array ${'$'}charges
                ) {}
            }
            """.trimIndent(),
            "charges",
        )

        assertEquals("List<Charge>", cmlType(field))
    }

    fun testPhpStanVarDoctrineCollectionGenericIsRead() {
        val field = fieldNamed(
            "Order.php",
            """
            <?php
            namespace App;
            class Charge {}
            class Order {
                /** @phpstan-var \Doctrine\Common\Collections\Collection<int, \App\Charge> */
                private ${'$'}charges;
            }
            """.trimIndent(),
            "charges",
        )

        assertEquals("List<Charge>", cmlType(field))
    }

    fun testCollectionElementReferenceMatchesExportedModel() {
        myFixture.configureByText(
            "Address.php",
            """
            <?php
            namespace App;
            class Address {}
            """.trimIndent(),
        )
        val field = fieldNamed(
            "Order.php",
            """
            <?php
            namespace App;
            class Order {
                /** @var list<\App\Address> */
                private array ${'$'}addresses;
            }
            """.trimIndent(),
            "addresses",
        )

        val effective = PhpFieldEffectiveType.forCmlInfo(field, project)
        assertTrue(
            PhpCollectionCmlType.referencesExportedModel(
                effective,
                project,
                PhpIndex.getInstance(project),
                setOf("\\App\\Address"),
            ),
        )
    }

    private fun cmlType(field: Field): String {
        val effective = PhpFieldEffectiveType.forCmlInfo(field, project)
        return PhpCollectionCmlType.formatForCml(effective, project, PhpIndex.getInstance(project))
    }

    private fun fieldNamed(fileName: String, code: String, fieldName: String): Field {
        val file = myFixture.configureByText(fileName, code)
        val classes = PsiTreeUtil.findChildrenOfType(file, PhpClass::class.java)
        return classes
            .flatMap { it.ownFields.toList() }
            .first { it.name == fieldName }
    }
}
