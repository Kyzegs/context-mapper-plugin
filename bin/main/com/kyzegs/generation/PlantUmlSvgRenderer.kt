package com.kyzegs.generation

import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

object PlantUmlSvgRenderer {

    fun renderFile(pumlPath: Path): List<Path> =
        renderFile(pumlPath, pumlPath.toAbsolutePath().normalize().parent)

    fun renderFile(pumlPath: Path, outputDir: Path): List<Path> {
        val normalized = pumlPath.toAbsolutePath().normalize()
        val normalizedOutput = outputDir.toAbsolutePath().normalize()
        if (!Files.isRegularFile(normalized)) {
            throw CmlDiagramGenerationException("PlantUML file does not exist: $normalized")
        }
        Files.createDirectories(normalizedOutput)
        val source = Files.readString(normalized, StandardCharsets.UTF_8)
        val blocks = splitPlantUmlBlocks(source)
        return blocks.mapIndexed { index, block ->
            val output = CmlDiagramPaths.svgOutputPath(normalizedOutput.resolve(normalized.fileName), index, blocks.size)
            Files.createDirectories(output.parent)
            renderBlock(block, output)
            output
        }
    }

    internal fun splitPlantUmlBlocks(source: String): List<String> {
        val blocks = mutableListOf<String>()
        val current = StringBuilder()
        var inBlock = false
        for (line in source.lineSequence()) {
            val trimmed = line.trimStart()
            if (!inBlock && trimmed.startsWith("@startuml", ignoreCase = true)) {
                inBlock = true
                current.clear()
            }
            if (inBlock) {
                current.appendLine(line)
                if (trimmed.startsWith("@enduml", ignoreCase = true)) {
                    blocks.add(current.toString())
                    current.clear()
                    inBlock = false
                }
            }
        }
        if (blocks.isNotEmpty()) return blocks
        return listOf(source)
    }

    private fun renderBlock(source: String, output: Path) {
        try {
            Files.newOutputStream(output).use { out ->
                val description = SourceStringReader(source)
                    .outputImage(out, FileFormatOption(FileFormat.SVG))
                    ?.description
                    .orEmpty()
                if (description.contains("error", ignoreCase = true)) {
                    throw CmlDiagramGenerationException("PlantUML reported an error while rendering ${output.fileName}: $description")
                }
            }
        } catch (ex: CmlDiagramGenerationException) {
            throw ex
        } catch (ex: Exception) {
            throw CmlDiagramGenerationException("Could not render ${output.fileName}: ${ex.message}", ex)
        }
    }
}
