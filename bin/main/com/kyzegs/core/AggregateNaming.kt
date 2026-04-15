package com.kyzegs.core

import com.kyzegs.cml.CmlIdentifier

object AggregateNaming {

    fun aggregateAndEntity(
        info: PhpClassInfo,
        mode: PrefixNamingMode,
        namePrefix: String = "",
    ): Pair<String, String> {
        val short = CmlIdentifier.sanitize("${namePrefix.trim()}${info.simpleName}")
        val pathStem = info.relativePathUnix.substringBeforeLast('.', info.relativePathUnix)
        val pathToken = CmlIdentifier.sanitize(pathStem.replace('/', '_'))

        val (aggPrefix, entPrefix) = when (mode) {
            PrefixNamingMode.NONE -> "" to ""
            PrefixNamingMode.IMMEDIATE_FOLDER -> {
                val folder = CmlIdentifier.sanitize(info.immediateSubfolderOfSelection)
                "${folder}_" to "${folder}_"
            }
            PrefixNamingMode.PATH_FROM_SELECTION_ROOT -> "${pathToken}_" to "${pathToken}_"
        }

        val aggregate = CmlIdentifier.sanitize("${aggPrefix}${short}")
        val entity = CmlIdentifier.sanitize("${entPrefix}$short")
        return aggregate to entity
    }
}
