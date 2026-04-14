package com.kyzegs.core

import java.nio.file.FileSystems
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Pure path/FQN filtering for tests and reuse from the PHP collector.
 */
object PathAndFqnFilters {

    fun passesFolderSegmentRules(
        relativePathUnix: String,
        includedSegments: Set<String>,
        excludedSegments: Set<String>,
    ): Boolean {
        val segments = relativePathUnix.split('/').filter { it.isNotEmpty() }
        if (excludedSegments.isNotEmpty() && segments.any { it in excludedSegments }) {
            return false
        }
        if (includedSegments.isNotEmpty() && segments.none { it in includedSegments }) {
            return false
        }
        return true
    }

    fun passesGlobRules(
        relativePathUnix: String,
        includedGlobs: List<String>,
        excludedGlobs: List<String>,
        selectionRoot: Path,
    ): Boolean {
        val normalized = relativePathUnix.trimStart('/')
        val path = selectionRoot.resolve(normalized).normalize()

        if (excludedGlobs.isNotEmpty()) {
            for (pattern in excludedGlobs) {
                if (pattern.isBlank()) continue
                val matcher = globMatcher(pattern.trim())
                if (matcher.matches(path) || matcher.matches(Paths.get(normalized))) {
                    return false
                }
            }
        }

        if (includedGlobs.isNotEmpty()) {
            var any = false
            for (pattern in includedGlobs) {
                if (pattern.isBlank()) continue
                val matcher = globMatcher(pattern.trim())
                if (matcher.matches(path) || matcher.matches(Paths.get(normalized))) {
                    any = true
                    break
                }
            }
            if (!any) return false
        }

        return true
    }

    fun passesFqnRegex(
        fqn: String,
        includePattern: Regex?,
        excludePattern: Regex?,
    ): Boolean {
        if (excludePattern != null && excludePattern.containsMatchIn(fqn)) {
            return false
        }
        if (includePattern != null && !includePattern.containsMatchIn(fqn)) {
            return false
        }
        return true
    }

    fun compileRegex(pattern: String): Regex? {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty()) return null
        return try {
            Regex(trimmed)
        } catch (_: Exception) {
            null
        }
    }

    fun parseLines(text: String): List<String> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

    fun parseSegmentSet(text: String): Set<String> =
        parseLines(text).mapTo(mutableSetOf()) { it.trim() }

    private fun globMatcher(pattern: String) =
        FileSystems.getDefault().getPathMatcher("glob:$pattern")
}
