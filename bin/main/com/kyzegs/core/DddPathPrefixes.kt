package com.kyzegs.core

/**
 * When [prefixes] is empty, every path passes. Otherwise `relativePathUnix` must match at least one
 * prefix (exact file in folder or nested under it). Prefixes use `/` and no leading slash.
 */
object DddPathPrefixes {

    fun passes(relativePathUnix: String, prefixes: List<String>): Boolean {
        val cleaned = prefixes.map { it.trim().trim('/') }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return true
        val rel = relativePathUnix.trimStart('/')
        return cleaned.any { p ->
            rel == p || rel.startsWith("$p/")
        }
    }

    fun parseLines(text: String): List<String> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
}
