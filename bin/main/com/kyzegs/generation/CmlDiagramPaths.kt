package com.kyzegs.generation

import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors

object CmlDiagramPaths {
    const val GENERATED_DIR_NAME = "src-gen"

    fun outputDir(projectBasePath: String?, cmlPath: Path): Path {
        val base = projectBasePath?.takeIf { it.isNotBlank() }?.let(Path::of)
            ?: cmlPath.toAbsolutePath().normalize().parent
            ?: Path.of(".").toAbsolutePath().normalize()
        return base.resolve(GENERATED_DIR_NAME).toAbsolutePath().normalize()
    }

    fun cmlBaseName(cmlPath: Path): String {
        val name = cmlPath.fileName.toString()
        return if (name.endsWith(".cml", ignoreCase = true)) name.dropLast(4) else name
    }

    fun generatedPlantUmlFiles(outputDir: Path, cmlPath: Path): List<Path> {
        if (!Files.isDirectory(outputDir)) return emptyList()
        val prefix = "${cmlBaseName(cmlPath)}_"
        Files.list(outputDir).use { stream ->
            return stream
                .filter { Files.isRegularFile(it) }
                .filter { it.fileName.toString().startsWith(prefix) }
                .filter { it.fileName.toString().endsWith(".puml", ignoreCase = true) }
                .sorted()
                .collect(Collectors.toList())
        }
    }

    fun isCmlFileName(name: String): Boolean =
        name.endsWith(".cml", ignoreCase = true)
}
