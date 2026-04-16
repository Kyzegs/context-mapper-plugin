package com.kyzegs.generation

import com.kyzegs.cml.CmlAggregate
import com.kyzegs.cml.CmlBoundedContext
import com.kyzegs.cml.CmlDocument
import com.kyzegs.cml.CmlDomainKind
import com.kyzegs.cml.CmlEntity
import com.kyzegs.cml.CmlFieldLine
import com.kyzegs.cml.CmlType
import com.kyzegs.cml.CmlWriter
import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertTrue

class CmlPlantUmlGeneratorTest {

    @Test
    fun generatesContextMapPlantUmlFromCmlFile() {
        val root = createTempDirectory("cml-puml")
        val cml = root.resolve("context-map.cml")
        val output = root.resolve("src-gen").createDirectories()
        cml.writeText(
            """
            BoundedContext Orders {
              Aggregate OrderAgg {
                Entity Order {
                  aggregateRoot
                  String id
                }
              }
            }

            ContextMap GeneratedPhpContextMap {
              type SYSTEM_LANDSCAPE
              state AS_IS
              contains Orders
            }
            """.trimIndent(),
        )

        val generated = CmlPlantUmlGenerator.generate(cml, output)

        assertTrue(output.resolve("context-map_ContextMap.puml").exists())
        assertTrue(generated.any { it.fileName.toString() == "context-map_ContextMap.puml" })
    }

    @Test
    fun generatedCmlWriterOutputParsesAndGeneratesPlantUml() {
        val root = createTempDirectory("writer-cml-puml")
        val cml = root.resolve("generated.cml")
        val output = root.resolve("src-gen").createDirectories()
        val text = CmlWriter.render(
            CmlDocument(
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
                                                type = CmlType.Nullable(CmlType.Named("String")),
                                                name = "customerName",
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                relationships = emptyList(),
            ),
        )
        cml.writeText(text)

        val generated = CmlPlantUmlGenerator.generate(cml, output)

        assertTrue(text.contains("String customerName nullable"))
        assertTrue(generated.any { it.fileName.toString() == "generated_ContextMap.puml" })
    }

    @Test
    fun blankFieldNamesAreSkippedBeforeContextMapperParsing() {
        val root = createTempDirectory("blank-field-cml-puml")
        val cml = root.resolve("generated.cml")
        val output = root.resolve("src-gen").createDirectories()
        val text = CmlWriter.render(
            CmlDocument(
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
                                            CmlFieldLine(
                                                type = CmlType.Named("String"),
                                                name = "description",
                                            ),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                relationships = emptyList(),
            ),
        )
        cml.writeText(text)

        val generated = CmlPlantUmlGenerator.generate(cml, output)

        assertTrue(!text.contains("- Customer"))
        assertTrue(text.contains("String ^description"))
        assertTrue(generated.any { it.fileName.toString() == "generated_ContextMap.puml" })
    }
}
