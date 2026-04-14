package com.kyzegs.cml

/**
 * One line inside a Context Mapper Entity / ValueObject block.
 * [reference] uses `- Type name` style (association / object reference).
 */
data class CmlFieldLine(
    val type: CmlType,
    val name: String,
    val reference: Boolean = false,
) {
    val typeDisplay: String
        get() = type.render()
}
