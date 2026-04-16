package com.kyzegs.generation

import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlantUmlSvgRendererTest {

    @Test
    fun splitsMultiplePlantUmlBlocks() {
        val blocks = PlantUmlSvgRenderer.splitPlantUmlBlocks(
            """
            @startuml
            Alice -> Bob: first
            @enduml
            @startuml
            Bob -> Alice: second
            @enduml
            """.trimIndent(),
        )

        assertEquals(2, blocks.size)
    }

    @Test
    fun rendersMinimalPlantUmlToSvg() {
        val puml = createTempDirectory("svg-render").resolve("sequence.puml")
        puml.writeText(
            """
            @startuml
            Alice -> Bob: hello
            @enduml
            """.trimIndent(),
        )

        val output = PlantUmlSvgRenderer.renderFile(puml).single()
        val svg = output.readText()

        assertEquals("sequence.svg", output.name)
        assertTrue(svg.contains("<svg"))
        assertFalse(svg.contains("Syntax Error", ignoreCase = true))
        assertFalse(svg.contains("PlantUML diagram error", ignoreCase = true))
    }

    @Test
    fun rendersMinimalPlantUmlToRequestedDirectory() {
        val sourceDir = createTempDirectory("svg-render-source")
        val outputDir = createTempDirectory("svg-render-output")
        val puml = sourceDir.resolve("sequence.puml")
        puml.writeText(
            """
            @startuml
            Alice -> Bob: hello
            @enduml
            """.trimIndent(),
        )

        val output = PlantUmlSvgRenderer.renderFile(puml, outputDir).single()

        assertEquals(outputDir.resolve("sequence.svg"), output)
        assertTrue(output.exists())
        assertFalse(sourceDir.resolve("sequence.svg").exists())
    }
}
