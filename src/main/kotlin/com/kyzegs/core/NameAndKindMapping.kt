package com.kyzegs.core

import java.nio.file.FileSystems
import java.nio.file.Paths

enum class CmlClassKindOverride(private val display: String) {
    AUTO("Auto"),
    ENTITY("Entity"),
    VALUE_OBJECT("ValueObject"),
    ;

    override fun toString(): String = display

    companion object {
        fun fromName(name: String?): CmlClassKindOverride =
            entries.firstOrNull { it.name == name || it.display == name } ?: AUTO
    }
}

enum class NameAndKindMatchType(private val display: String) {
    FOLDER_SEGMENT("Folder segment"),
    PATH_GLOB("Path glob"),
    FQN_REGEX("FQN regex"),
    ;

    override fun toString(): String = display

    companion object {
        fun fromName(name: String?): NameAndKindMatchType =
            entries.firstOrNull { it.name == name || it.display == name } ?: FOLDER_SEGMENT
    }
}

class NameAndKindMappingRule() {
    @JvmField
    var enabled: Boolean = true

    @JvmField
    var matchTypeName: String = NameAndKindMatchType.FOLDER_SEGMENT.name

    @JvmField
    var pattern: String = ""

    @JvmField
    var prefix: String = ""

    @JvmField
    var kindName: String = CmlClassKindOverride.AUTO.name

    constructor(
        enabled: Boolean,
        matchType: NameAndKindMatchType,
        pattern: String,
        prefix: String = "",
        kind: CmlClassKindOverride = CmlClassKindOverride.AUTO,
    ) : this() {
        this.enabled = enabled
        this.matchTypeName = matchType.name
        this.pattern = pattern
        this.prefix = prefix
        this.kindName = kind.name
    }

    fun matchType(): NameAndKindMatchType = NameAndKindMatchType.fromName(matchTypeName)

    fun kind(): CmlClassKindOverride = CmlClassKindOverride.fromName(kindName)

    fun copyRule(): NameAndKindMappingRule =
        NameAndKindMappingRule(enabled, matchType(), pattern, prefix, kind())

    fun sameContent(other: NameAndKindMappingRule): Boolean =
        enabled == other.enabled &&
            matchType() == other.matchType() &&
            pattern == other.pattern &&
            prefix == other.prefix &&
            kind() == other.kind()
}

data class NameAndKindMappingResult(
    val prefix: String = "",
    val kind: CmlClassKindOverride = CmlClassKindOverride.AUTO,
)

object NameAndKindMappingResolver {

    fun resolve(info: PhpClassInfo, rules: List<NameAndKindMappingRule>): NameAndKindMappingResult {
        for (rule in rules) {
            if (!rule.enabled) continue
            if (validationError(rule) != null) continue
            if (!matches(info, rule)) continue
            return NameAndKindMappingResult(
                prefix = rule.prefix.trim(),
                kind = rule.kind(),
            )
        }
        return NameAndKindMappingResult()
    }

    fun firstValidationError(rules: List<NameAndKindMappingRule>): String? {
        for ((index, rule) in rules.withIndex()) {
            validationError(rule)?.let { return "Rule ${index + 1}: $it" }
        }
        return null
    }

    fun validationError(rule: NameAndKindMappingRule): String? {
        if (!rule.enabled) return null
        val pattern = rule.pattern.trim()
        if (pattern.isEmpty()) return "pattern is required"
        if (rule.prefix.trim().isEmpty() && rule.kind() == CmlClassKindOverride.AUTO) {
            return "prefix or kind is required"
        }
        return when (rule.matchType()) {
            NameAndKindMatchType.FOLDER_SEGMENT -> null
            NameAndKindMatchType.PATH_GLOB -> runCatching {
                FileSystems.getDefault().getPathMatcher("glob:$pattern")
            }.exceptionOrNull()?.let { "invalid glob pattern: $pattern" }
            NameAndKindMatchType.FQN_REGEX -> runCatching {
                Regex(pattern)
            }.exceptionOrNull()?.let { "invalid FQN regex: ${it.message ?: pattern}" }
        }
    }

    private fun matches(info: PhpClassInfo, rule: NameAndKindMappingRule): Boolean {
        val pattern = rule.pattern.trim()
        return when (rule.matchType()) {
            NameAndKindMatchType.FOLDER_SEGMENT ->
                info.relativePathUnix.split('/').any { it == pattern }
            NameAndKindMatchType.PATH_GLOB -> {
                val normalized = info.relativePathUnix.trimStart('/')
                FileSystems.getDefault().getPathMatcher("glob:$pattern").matches(Paths.get(normalized))
            }
            NameAndKindMatchType.FQN_REGEX ->
                Regex(pattern).containsMatchIn(info.fqn)
        }
    }
}
