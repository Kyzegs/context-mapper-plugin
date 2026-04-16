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

    fun svgOutputPath(pumlPath: Path, blockIndex: Int, blockCount: Int): Path {
        require(blockIndex >= 0) { "blockIndex must be zero or greater" }
        require(blockCount > 0) { "blockCount must be greater than zero" }
        val fileName = pumlPath.fileName.toString()
        val baseName = fileName.substringBeforeLast('.', fileName)
        val svgName = if (blockCount == 1 || blockIndex == 0) {
            "$baseName.svg"
        } else {
            "${baseName}_${blockIndex + 1}.svg"
        }
        return pumlPath.resolveSibling(svgName)
    }

    fun isCmlFileName(name: String): Boolean =
        name.endsWith(".cml", ignoreCase = true)

    fun isPlantUmlFileName(name: String): Boolean =
        name.endsWith(".puml", ignoreCase = true) || name.endsWith(".plantuml", ignoreCase = true)
}
