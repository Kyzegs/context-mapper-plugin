package com.kyzegs.core

/**
 * Minimal description of a PHP class used for grouping and CML generation (no PSI).
 */
data class PhpClassInfo(
    val fqn: String,
    /** Path relative to the user-selected root, using '/' (no leading slash). */
    val relativePathUnix: String,
) {
    val simpleName: String
        get() = fqn.substringAfterLast('\\').substringAfterLast('.')

    val namespaceSegments: List<String>
        get() {
            val ns = fqn.substringBeforeLast('\\', "")
            if (ns.isEmpty()) return emptyList()
            return ns.split('\\').filter { it.isNotEmpty() }
        }

    val immediateSubfolderOfSelection: String
        get() {
            val dir = relativePathUnix.substringBeforeLast('/', "")
            val first = dir.substringBefore('/')
            return first.ifEmpty { "Root" }
        }
}
