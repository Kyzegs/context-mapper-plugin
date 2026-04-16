package com.kyzegs.cml

/**
 * Sanitize names for CML identifiers (alphanumeric + underscore, start with letter).
 */
object CmlIdentifier {

    fun sanitize(raw: String): String {
        if (raw.isBlank()) return "Unnamed"
        val mapped = buildString(raw.length) {
            for (ch in raw) {
                when {
                    ch.isLetterOrDigit() -> append(ch)
                    ch == '_' -> append(ch)
                    else -> append('_')
                }
            }
        }
        var result = mapped.replace(Regex("_+"), "_").trim('_')
        if (result.isEmpty()) result = "Unnamed"
        if (result.first().isDigit()) result = "N$result"
        if (!result.first().isLetter()) result = "Ctx_$result"
        return if (KEYWORDS.contains(result)) "${result}_" else result
    }

    fun relationshipName(consumer: String, supplier: String, index: Int): String =
        sanitize("Rel_${consumer}_${supplier}_$index")

    fun escapeMemberName(raw: String): String {
        val name = raw.trim()
        if (name.startsWith("^")) return name
        return if (MEMBER_KEYWORDS.contains(name)) "^$name" else name
    }

    private val KEYWORDS = setOf(
        "ContextMap", "BoundedContext", "Aggregate", "Entity", "contains", "type", "state",
    )

    private val MEMBER_KEYWORDS = setOf(
        "Application",
        "ApplicationPart",
        "Aggregate",
        "BasicType",
        "BoundedContext",
        "Command",
        "CommandEvent",
        "ContextMap",
        "Coordination",
        "DataTransferObject",
        "Domain",
        "DomainEvent",
        "Entity",
        "Event",
        "Flow",
        "Module",
        "Repository",
        "Resource",
        "Service",
        "Stakeholder",
        "StakeholderGroup",
        "Stakeholders",
        "Subdomain",
        "TacticDDDApplication",
        "Trait",
        "UseCase",
        "UserStory",
        "Value",
        "ValueCluster",
        "ValueEpic",
        "ValueNarrative",
        "ValueObject",
        "ValueRegister",
        "aggregateRoot",
        "association",
        "basePackage",
        "belongsTo",
        "businessModel",
        "cache",
        "contains",
        "description",
        "domainVisionStatement",
        "downstreamRights",
        "evolution",
        "extends",
        "gap",
        "hint",
        "implementationTechnology",
        "implements",
        "knowledgeLevel",
        "nullable",
        "owner",
        "package",
        "persistent",
        "realizes",
        "refines",
        "required",
        "responsibilities",
        "state",
        "type",
        "with",
    )
}
