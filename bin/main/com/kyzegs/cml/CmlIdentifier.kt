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

    private val KEYWORDS = setOf(
        "ContextMap", "BoundedContext", "Aggregate", "Entity", "contains", "type", "state",
    )
}
