package com.kyzegs.core

enum class BoundedContextGroupingStrategy {
    PER_IMMEDIATE_SUBFOLDER,
    SINGLE_CONTEXT,
    PER_NAMESPACE_SEGMENT,
}

enum class PrefixNamingMode {
    NONE,
    IMMEDIATE_FOLDER,
    PATH_FROM_SELECTION_ROOT,
}
