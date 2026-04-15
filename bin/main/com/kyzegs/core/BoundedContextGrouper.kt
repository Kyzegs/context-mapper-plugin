package com.kyzegs.core

import com.kyzegs.cml.CmlIdentifier

object BoundedContextGrouper {

    const val SINGLE_CONTEXT_KEY = "GeneratedPhpContext"

    fun groupingKey(
        info: PhpClassInfo,
        strategy: BoundedContextGroupingStrategy,
        namespaceDepth: Int,
    ): String {
        return when (strategy) {
            BoundedContextGroupingStrategy.SINGLE_CONTEXT -> SINGLE_CONTEXT_KEY
            BoundedContextGroupingStrategy.PER_IMMEDIATE_SUBFOLDER -> info.immediateSubfolderOfSelection
            BoundedContextGroupingStrategy.PER_NAMESPACE_SEGMENT -> namespaceKey(info, namespaceDepth)
        }
    }

    fun sanitizeBoundedContextName(rawKey: String): String = CmlIdentifier.sanitize(rawKey)

    private fun namespaceKey(info: PhpClassInfo, depth: Int): String {
        val segments = info.namespaceSegments
        if (segments.isEmpty()) return CmlIdentifier.sanitize(info.simpleName + "_Ns")
        val d = depth.coerceAtLeast(1)
        val take = segments.take(d)
        return CmlIdentifier.sanitize(take.joinToString("_"))
    }
}
