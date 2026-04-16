package com.kyzegs.generation

import org.contextmapper.dsl.generator.PlantUMLGenerator
import org.contextmapper.dsl.standalone.ContextMapperStandaloneSetup
import org.eclipse.emf.ecore.resource.Resource
import java.nio.file.Files
import java.nio.file.Path

object CmlPlantUmlGenerator {

    fun generate(cmlPath: Path, outputDir: Path): List<Path> {
        val normalizedCml = cmlPath.toAbsolutePath().normalize()
        val normalizedOutput = outputDir.toAbsolutePath().normalize()
        if (!Files.isRegularFile(normalizedCml)) {
            throw CmlDiagramGenerationException("CML file does not exist: $normalizedCml")
        }
        Files.createDirectories(normalizedOutput)

        val api = ContextMapperStandaloneSetup.getStandaloneAPI()
        val resource = try {
            api.loadCML(normalizedCml.toFile())
        } catch (ex: Exception) {
            throw CmlDiagramGenerationException("Could not parse ${normalizedCml.fileName}: ${ex.message}", ex)
        }

        val parseErrors = resource.errors
        if (parseErrors.isNotEmpty()) {
            throw CmlDiagramGenerationException(formatDiagnostics(normalizedCml, parseErrors))
        }

        try {
            api.callGenerator(resource, PlantUMLGenerator(), normalizedOutput.toString())
        } catch (ex: Exception) {
            throw CmlDiagramGenerationException("Could not generate PlantUML for ${normalizedCml.fileName}: ${ex.message}", ex)
        }

        val generated = CmlDiagramPaths.generatedPlantUmlFiles(normalizedOutput, normalizedCml)
        if (generated.isEmpty()) {
            throw CmlDiagramGenerationException(
                "Context Mapper did not generate PlantUML files for ${normalizedCml.fileName}.",
            )
        }
        return generated
    }

    internal fun formatDiagnostics(cmlPath: Path, diagnostics: List<Resource.Diagnostic>): String {
        val details = diagnostics.take(5).joinToString("; ") { diagnostic ->
            val location = when {
                diagnostic.line > 0 && diagnostic.column > 0 -> "${diagnostic.line}:${diagnostic.column}"
                diagnostic.line > 0 -> diagnostic.line.toString()
                else -> "unknown location"
            }
            "$location ${diagnostic.message}"
        }
        val suffix = if (diagnostics.size > 5) " and ${diagnostics.size - 5} more" else ""
        return "CML parse errors in ${cmlPath.fileName}: $details$suffix"
    }
}
