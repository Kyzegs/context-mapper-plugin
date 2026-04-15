package com.kyzegs.settings

import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.dsl.builder.Align
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.rows
import com.intellij.ui.table.JBTable
import com.kyzegs.MyMessageBundle
import com.kyzegs.core.CmlClassKindOverride
import com.kyzegs.core.NameAndKindMappingResolver
import com.kyzegs.core.NameAndKindMappingRule
import com.kyzegs.core.NameAndKindMatchType
import com.kyzegs.core.PrefixNamingMode
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.nio.file.FileSystems
import java.util.regex.PatternSyntaxException
import javax.swing.DefaultCellEditor
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.table.AbstractTableModel

class PhpContextMapperConfigurable : BoundConfigurable(MyMessageBundle.message("settings.display.name")) {

    private val settings = PhpContextMapperSettings.getInstance()
    private val mappingRules = mutableListOf<NameAndKindMappingRule>()
    private var mappingRulesModel: MappingRulesTableModel? = null

    override fun createPanel(): DialogPanel {
        val state = settings.state
        resetMappingRulesFromState()
        return panel {
            row {
                text(MyMessageBundle.message("settings.scan.hint"))
            }

            group(MyMessageBundle.message("settings.defaults.group")) {
                row {
                    text(MyMessageBundle.message("settings.defaults.hint"))
                }
                row {
                    checkBox(MyMessageBundle.message("settings.infer.relationships"))
                        .bindSelected({ state.inferRelationships }, { state.inferRelationships = it })
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.infer.relationships.tooltip")
                        }
                }
                row(MyMessageBundle.message("settings.default.prefix")) {
                    comboBox(PrefixNamingMode.entries.toList())
                        .bindItem(
                            { settings.prefixNamingMode() },
                            { state.prefixNamingModeName = (it ?: PrefixNamingMode.NONE).name },
                        )
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.default.prefix.tooltip")
                        }
                }
            }

            group(MyMessageBundle.message("settings.mappings.group")) {
                row {
                    text(MyMessageBundle.message("settings.mappings.hint"))
                }
                row {
                    cell(createMappingRulesPanel())
                        .align(Align.FILL)
                }
            }

            group(MyMessageBundle.message("settings.path.filters.group")) {
                row {
                    text(MyMessageBundle.message("settings.path.filters.hint"))
                }
                row(MyMessageBundle.message("settings.excluded.folders")) {
                    textArea()
                        .rows(4)
                        .columns(40)
                        .bindText({ state.excludedFolderSegmentsText }, { state.excludedFolderSegmentsText = it })
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.excluded.folders.tooltip")
                        }
                        .align(Align.FILL)
                }
                row(MyMessageBundle.message("settings.included.folders")) {
                    textArea()
                        .rows(3)
                        .columns(40)
                        .bindText({ state.includedFolderSegmentsText }, { state.includedFolderSegmentsText = it })
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.included.folders.tooltip")
                        }
                        .align(Align.FILL)
                }
                row(MyMessageBundle.message("settings.excluded.globs")) {
                    textArea()
                        .rows(3)
                        .columns(40)
                        .bindText({ state.excludedPathGlobsText }, { state.excludedPathGlobsText = it })
                        .validationOnApply { component -> validateGlobLines(component) }
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.excluded.globs.tooltip")
                        }
                        .align(Align.FILL)
                }
                row(MyMessageBundle.message("settings.included.globs")) {
                    textArea()
                        .rows(3)
                        .columns(40)
                        .bindText({ state.includedPathGlobsText }, { state.includedPathGlobsText = it })
                        .validationOnApply { component -> validateGlobLines(component) }
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.included.globs.tooltip")
                        }
                        .align(Align.FILL)
                }
            }

            group(MyMessageBundle.message("settings.fqn.filters.group")) {
                row {
                    text(MyMessageBundle.message("settings.fqn.filters.hint"))
                }
                row(MyMessageBundle.message("settings.include.fqn.regex")) {
                    textField()
                        .bindText({ state.includeFqnRegex }, { state.includeFqnRegex = it })
                        .validationOnApply { component -> validateRegex(component) }
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.include.fqn.regex.tooltip")
                        }
                        .align(Align.FILL)
                }
                row(MyMessageBundle.message("settings.exclude.fqn.regex")) {
                    textField()
                        .bindText({ state.excludeFqnRegex }, { state.excludeFqnRegex = it })
                        .validationOnApply { component -> validateRegex(component) }
                        .applyToComponent {
                            toolTipText = MyMessageBundle.message("settings.exclude.fqn.regex.tooltip")
                        }
                        .align(Align.FILL)
                }
            }
        }
    }

    override fun isModified(): Boolean =
        super.isModified() || !sameRules(mappingRules, settings.state.nameAndKindMappings)

    override fun reset() {
        super.reset()
        resetMappingRulesFromState()
    }

    override fun apply() {
        NameAndKindMappingResolver.firstValidationError(mappingRules)?.let {
            throw ConfigurationException(MyMessageBundle.message("settings.error.mapping.rule", it))
        }
        super.apply()
        settings.state.nameAndKindMappings = mappingRules.map { it.copyRule() }.toMutableList()
    }

    private fun resetMappingRulesFromState() {
        mappingRules.clear()
        mappingRules.addAll(settings.state.nameAndKindMappings.map { it.copyRule() })
        mappingRulesModel?.fireTableDataChanged()
    }

    private fun createMappingRulesPanel(): JComponent {
        val model = MappingRulesTableModel()
        mappingRulesModel = model
        val table = JBTable(model).apply {
            rowHeight = rowHeight.coerceAtLeast(24)
            fillsViewportHeight = true
            autoCreateRowSorter = false
            emptyText.text = MyMessageBundle.message("settings.mappings.empty")
            columnModel.getColumn(0).preferredWidth = 72
            columnModel.getColumn(1).preferredWidth = 130
            columnModel.getColumn(2).preferredWidth = 260
            columnModel.getColumn(3).preferredWidth = 90
            columnModel.getColumn(4).preferredWidth = 120
            columnModel.getColumn(1).cellEditor = DefaultCellEditor(
                JComboBox(NameAndKindMatchType.entries.toTypedArray()),
            )
            columnModel.getColumn(4).cellEditor = DefaultCellEditor(
                JComboBox(CmlClassKindOverride.entries.toTypedArray()),
            )
            toolTipText = MyMessageBundle.message("settings.mappings.tooltip")
        }

        val buttons = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        buttons.add(JButton(MyMessageBundle.message("settings.mappings.add")).apply {
            addActionListener {
                mappingRules.add(NameAndKindMappingRule())
                model.fireTableRowsInserted(mappingRules.lastIndex, mappingRules.lastIndex)
                table.setRowSelectionInterval(mappingRules.lastIndex, mappingRules.lastIndex)
            }
        })
        buttons.add(JButton(MyMessageBundle.message("settings.mappings.remove")).apply {
            addActionListener {
                val row = selectedModelRow(table) ?: return@addActionListener
                mappingRules.removeAt(row)
                model.fireTableDataChanged()
                if (mappingRules.isNotEmpty()) {
                    val next = row.coerceAtMost(mappingRules.lastIndex)
                    table.setRowSelectionInterval(next, next)
                }
            }
        })
        buttons.add(JButton(MyMessageBundle.message("settings.mappings.up")).apply {
            addActionListener {
                val row = selectedModelRow(table) ?: return@addActionListener
                if (row <= 0) return@addActionListener
                mappingRules.swap(row, row - 1)
                model.fireTableDataChanged()
                table.setRowSelectionInterval(row - 1, row - 1)
            }
        })
        buttons.add(JButton(MyMessageBundle.message("settings.mappings.down")).apply {
            addActionListener {
                val row = selectedModelRow(table) ?: return@addActionListener
                if (row >= mappingRules.lastIndex) return@addActionListener
                mappingRules.swap(row, row + 1)
                model.fireTableDataChanged()
                table.setRowSelectionInterval(row + 1, row + 1)
            }
        })

        return JPanel(BorderLayout()).apply {
            add(JBScrollPane(table).apply { preferredSize = java.awt.Dimension(720, 150) }, BorderLayout.CENTER)
            add(buttons, BorderLayout.SOUTH)
        }
    }

    private inner class MappingRulesTableModel : AbstractTableModel() {
        override fun getRowCount(): Int = mappingRules.size

        override fun getColumnCount(): Int = 5

        override fun getColumnName(column: Int): String = when (column) {
            0 -> MyMessageBundle.message("settings.mappings.col.enabled")
            1 -> MyMessageBundle.message("settings.mappings.col.match")
            2 -> MyMessageBundle.message("settings.mappings.col.pattern")
            3 -> MyMessageBundle.message("settings.mappings.col.prefix")
            4 -> MyMessageBundle.message("settings.mappings.col.kind")
            else -> ""
        }

        override fun getColumnClass(columnIndex: Int): Class<*> = when (columnIndex) {
            0 -> java.lang.Boolean::class.java
            1 -> NameAndKindMatchType::class.java
            4 -> CmlClassKindOverride::class.java
            else -> String::class.java
        }

        override fun isCellEditable(rowIndex: Int, columnIndex: Int): Boolean = true

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val rule = mappingRules[rowIndex]
            return when (columnIndex) {
                0 -> rule.enabled
                1 -> rule.matchType()
                2 -> rule.pattern
                3 -> rule.prefix
                4 -> rule.kind()
                else -> ""
            }
        }

        override fun setValueAt(value: Any?, rowIndex: Int, columnIndex: Int) {
            val rule = mappingRules[rowIndex]
            when (columnIndex) {
                0 -> rule.enabled = value as Boolean
                1 -> rule.matchTypeName = (value as? NameAndKindMatchType ?: NameAndKindMatchType.fromName(value?.toString())).name
                2 -> rule.pattern = value?.toString().orEmpty()
                3 -> rule.prefix = value?.toString().orEmpty()
                4 -> rule.kindName = (value as? CmlClassKindOverride ?: CmlClassKindOverride.fromName(value?.toString())).name
            }
            fireTableRowsUpdated(rowIndex, rowIndex)
        }
    }

    private fun selectedModelRow(table: JTable): Int? {
        val selected = table.selectedRow
        if (selected < 0) return null
        return table.convertRowIndexToModel(selected)
    }

    private fun MutableList<NameAndKindMappingRule>.swap(a: Int, b: Int) {
        val tmp = this[a]
        this[a] = this[b]
        this[b] = tmp
    }

    private fun sameRules(
        left: List<NameAndKindMappingRule>,
        right: List<NameAndKindMappingRule>,
    ): Boolean =
        left.size == right.size && left.indices.all { left[it].sameContent(right[it]) }

    private fun validateRegex(field: JTextField): ValidationInfo? {
        val text = field.text.trim()
        if (text.isEmpty()) return null
        return try {
            Regex(text)
            null
        } catch (ex: PatternSyntaxException) {
            ValidationInfo(MyMessageBundle.message("settings.error.regex", ex.description), field)
        } catch (ex: IllegalArgumentException) {
            ValidationInfo(MyMessageBundle.message("settings.error.regex", ex.message ?: ex.toString()), field)
        }
    }

    private fun validateGlobLines(area: JTextArea): ValidationInfo? {
        for (line in area.text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
            try {
                FileSystems.getDefault().getPathMatcher("glob:$line")
            } catch (ex: Exception) {
                return ValidationInfo(MyMessageBundle.message("settings.error.glob", line), area)
            }
        }
        return null
    }
}
