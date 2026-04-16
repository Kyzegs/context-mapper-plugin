package com.kyzegs.generation

import kotlin.io.path.createDirectories
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

class CmlDiagramPathsTest {

    @Test
    fun outputDirUsesProjectBasePath() {
        val root = createTempDirectory("project")
        val cml = root.resolve("models/context-map.cml")

        assertEquals(
            root.resolve("src-gen").toAbsolutePath().normalize(),
            CmlDiagramPaths.outputDir(root.toString(), cml),
        )
    }

    @Test
    fun outputDirFallsBackToCmlParent() {
        val root = createTempDirectory("model-parent")
        val cml = root.resolve("context-map.cml")

        assertEquals(
            root.resolve("src-gen").toAbsolutePath().normalize(),
            CmlDiagramPaths.outputDir(null, cml),
        )
    }

    @Test
    fun generatedPlantUmlFilesMatchCmlBaseName() {
        val root = createTempDirectory("puml-detect")
        val output = root.resolve("src-gen").createDirectories()
        val cml = root.resolve("context-map.cml")
        output.resolve("context-map_ContextMap.puml").writeText("@startuml\n@enduml\n")
        output.resolve("context-map_BC_Orders.puml").writeText("@startuml\n@enduml\n")
        output.resolve("other_ContextMap.puml").writeText("@startuml\n@enduml\n")
        output.resolve("context-map.txt").writeText("ignored")

        assertEquals(
            listOf(
                output.resolve("context-map_BC_Orders.puml"),
                output.resolve("context-map_ContextMap.puml"),
            ),
            CmlDiagramPaths.generatedPlantUmlFiles(output, cml),
        )
    }

    @Test
    fun svgOutputPathSuffixesAdditionalBlocks() {
        val puml = createTempDirectory("svg-name").resolve("diagram.puml")

        assertEquals(puml.resolveSibling("diagram.svg"), CmlDiagramPaths.svgOutputPath(puml, 0, 1))
        assertEquals(puml.resolveSibling("diagram.svg"), CmlDiagramPaths.svgOutputPath(puml, 0, 2))
        assertEquals(puml.resolveSibling("diagram_2.svg"), CmlDiagramPaths.svgOutputPath(puml, 1, 2))
    }
}
