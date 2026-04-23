package com.kyzegs.dialog

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptor
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.TableSpeedSearch
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.JBUI
import com.kyzegs.MyMessageBundle
import com.kyzegs.core.BoundedContextGrouper
import com.kyzegs.core.BoundedContextGroupingStrategy
import com.kyzegs.core.CmlClassKindOverride
import com.kyzegs.core.DddPathPrefixes
import com.kyzegs.core.NameAndKindMappingResolver
import com.kyzegs.core.PhpClassInfo
import com.kyzegs.core.PrefixNamingMode
import com.kyzegs.php.ContextMapGenerationChoices
import com.kyzegs.php.ScanParameters
import com.kyzegs.php.ScannedClassRow
import com.kyzegs.settings.PhpContextMapperSettings
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.DefaultCellEditor
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JSpinner
import javax.swing.JComboBox
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.SpinnerNumberModel
import javax.swing.table.AbstractTableModel

class ContextMapGenerationDialog(
    private val project: Project,
    private val selectionRoots: List<VirtualFile>,
    initialRows: List<ScannedClassRow>,
    initialParams: ScanParameters,
    private val settings: PhpContextMapperSettings,
    private val onRescan: (ScanParameters) -> List<ScannedClassRow>,
) : DialogWrapper(project) {

    private var scanParameters: ScanParameters = initialParams

    private val prefixesArea = JTextArea(3, 48)
    private val groupingCombo = ComboBox(BoundedContextGroupingStrategy.entries.toTypedArray())
    private val depthSpinner = JSpinner(SpinnerNumberModel(initialParams.namespaceGroupingDepth, 1, 20, 1))
    private val inferCb = JCheckBox(
        MyMessageBundle.message("dialog.infer.relationships"),
        settings.state.inferRelationships,
    )
    private val prefixCombo = ComboBox(PrefixNamingMode.entries.toTypedArray())

    private val bcPanel = JPanel(GridBagLayout())
    private val bcInclude = LinkedHashMap<String, JCheckBox>()
    private val bcNameField = LinkedHashMap<String, JTextField>()

    private val classRows = mutableListOf<DialogClassRow>()
    private lateinit var table: JBTable
    private lateinit var tableModel: ClassTableModel

    var resultChoices: ContextMapGenerationChoices? = null
        private set

    data class DialogClassRow(
        val scanned: ScannedClassRow,
        var include: Boolean = true,
        var kindOverride: CmlClassKindOverride = CmlClassKindOverride.AUTO,
        var namePrefix: String = "",
        var isRoot: Boolean = false,
        var parentRootFqn: String = "",
    )

    init {
        title = MyMessageBundle.message("dialog.generate.title")
        groupingCombo.selectedItem = initialParams.groupingStrategy
        depthSpinner.value = initialParams.namespaceGroupingDepth
        prefixesArea.text = initialParams.dddPathPrefixes.joinToString("\n")
        prefixCombo.selectedItem = settings.prefixNamingMode()
        installTooltips()
        populateClassRows(initialRows)
        init()
        initValidation()
    }

    private fun installTooltips() {
        prefixesArea.toolTipText = MyMessageBundle.message("dialog.ddd.prefixes.tooltip")
        groupingCombo.toolTipText = MyMessageBundle.message("dialog.grouping.tooltip")
        depthSpinner.toolTipText = MyMessageBundle.message("dialog.namespace.depth.tooltip")
        inferCb.toolTipText = MyMessageBundle.message("dialog.infer.relationships.tooltip")
        prefixCombo.toolTipText = MyMessageBundle.message("dialog.entity.naming.tooltip")
    }

    private fun populateClassRows(rows: List<ScannedClassRow>) {
        classRows.clear()
        val mappings = settings.nameAndKindMappingRules()
        classRows.addAll(
            rows.map { scanned ->
                val info = PhpClassInfo(scanned.fqn, scanned.relativePathUnix)
                val mapped = NameAndKindMappingResolver.resolve(info, mappings)
                DialogClassRow(
                    scanned = scanned,
                    kindOverride = if (scanned.isEnum) CmlClassKindOverride.AUTO else mapped.kind,
                    namePrefix = mapped.prefix,
                ).apply {
                    if (effectiveKind(this) == CmlClassKindOverride.VALUE_OBJECT) {
                        isRoot = false
                    }
                }
            },
        )
        rebuildBoundedContextPanel()
        if (::tableModel.isInitialized) {
            tableModel.fireTableDataChanged()
        }
    }

    private fun rebuildBoundedContextPanel() {
        bcPanel.removeAll()
        bcInclude.clear()
        bcNameField.clear()
        val keys = classRows.map { it.scanned.rawBoundedContextKey }.distinct().sorted()
        var r = 0
        val c0 = GridBagConstraints().apply {
            gridx = 0
            anchor = GridBagConstraints.WEST
            insets = JBUI.insets(2, 4, 2, 8)
        }
        val c1 = GridBagConstraints().apply {
            gridx = 1
            weightx = 1.0
            fill = GridBagConstraints.HORIZONTAL
            insets = JBUI.insets(2, 4, 2, 8)
        }
        for (key in keys) {
            val include = JCheckBox(MyMessageBundle.message("dialog.bc.include"), true)
            val name = JTextField(BoundedContextGrouper.sanitizeBoundedContextName(key), 24)
            include.toolTipText = MyMessageBundle.message("dialog.bc.include.tooltip")
            name.toolTipText = MyMessageBundle.message("dialog.bc.name.tooltip")
            bcInclude[key] = include
            bcNameField[key] = name
            val label = JLabel(key)
            label.toolTipText = MyMessageBundle.message("dialog.bc.raw.tooltip", key)
            c0.gridy = r
            c1.gridy = r
            bcPanel.add(include, c0)
            bcPanel.add(name, c1)
            val rowFinal = r
            include.addActionListener {
                val en = include.isSelected
                classRows.filter { it.scanned.rawBoundedContextKey == key }.forEach { it.include = en }
                if (::tableModel.isInitialized) {
                    tableModel.fireTableDataChanged()
                }
            }
            r++
            val cLabel = GridBagConstraints().apply {
                gridx = 2
                gridy = rowFinal
                weightx = 0.0
                anchor = GridBagConstraints.WEST
                insets = JBUI.insets(2, 4, 2, 8)
            }
            bcPanel.add(label, cLabel)
        }
    }

    override fun getDimensionServiceKey(): String = "PhpContextMapper.GenerationDialog"

    override fun getPreferredFocusedComponent(): JComponent? =
        if (::table.isInitialized) table else prefixesArea

    override fun createCenterPanel(): JComponent {
        val top = createOptionsPanel()
        createClassTable()

        val center = JPanel(BorderLayout())
        center.add(top, BorderLayout.NORTH)
        center.add(
            JBScrollPane(table).apply { preferredSize = JBUI.size(820, 360) },
            BorderLayout.CENTER,
        )
        center.add(
            JLabel(MyMessageBundle.message("dialog.class.hint")),
            BorderLayout.SOUTH,
        )
        return center
    }

    private fun createOptionsPanel(): JPanel {
        val top = JPanel(GridBagLayout())
        var tr = 0

        fun addSection(title: String, hint: String? = null) {
            val titleLabel = JLabel(title).apply {
                font = font.deriveFont(Font.BOLD)
            }
            top.add(
                titleLabel,
                GridBagConstraints().apply {
                    gridx = 0
                    gridy = tr
                    gridwidth = 2
                    anchor = GridBagConstraints.WEST
                    insets = JBUI.insets(10, 4, 2, 8)
                },
            )
            tr++
            if (hint != null) {
                top.add(
                    JLabel(hint),
                    GridBagConstraints().apply {
                        gridx = 0
                        gridy = tr
                        gridwidth = 2
                        anchor = GridBagConstraints.WEST
                        insets = JBUI.insets(0, 4, 6, 8)
                    },
                )
                tr++
            }
        }

        fun addTop(label: String, comp: JComponent, tooltip: String? = null) {
            val lc = GridBagConstraints().apply {
                gridx = 0
                gridy = tr
                anchor = GridBagConstraints.NORTHWEST
                insets = JBUI.insets(4, 4, 4, 8)
            }
            val labelComponent = JLabel(label)
            if (tooltip != null) {
                labelComponent.toolTipText = tooltip
                comp.toolTipText = tooltip
            }
            val cc = GridBagConstraints().apply {
                gridx = 1
                gridy = tr
                weightx = 1.0
                fill = GridBagConstraints.HORIZONTAL
                insets = JBUI.insets(4, 4, 4, 8)
            }
            top.add(labelComponent, lc)
            top.add(comp, cc)
            tr++
        }

        addSection(
            MyMessageBundle.message("dialog.scan.section"),
            MyMessageBundle.message("dialog.scan.section.hint"),
        )

        addTop(
            MyMessageBundle.message("dialog.ddd.prefixes"),
            createPrefixesSelector(),
            MyMessageBundle.message("dialog.ddd.prefixes.tooltip"),
        )

        val groupingRow = JPanel(FlowLayout(FlowLayout.LEFT, 8, 0))
        groupingRow.add(
            JLabel(MyMessageBundle.message("dialog.grouping")).apply {
                toolTipText = MyMessageBundle.message("dialog.grouping.tooltip")
            },
        )
        groupingRow.add(groupingCombo)
        groupingRow.add(
            JLabel(MyMessageBundle.message("dialog.namespace.depth")).apply {
                toolTipText = MyMessageBundle.message("dialog.namespace.depth.tooltip")
            },
        )
        groupingRow.add(depthSpinner)
        val refresh = JButton(MyMessageBundle.message("dialog.refresh.scan"))
        refresh.toolTipText = MyMessageBundle.message("dialog.refresh.scan.tooltip")
        refresh.addActionListener {
            runRefreshScan()
        }
        groupingRow.add(refresh)
        top.add(
            groupingRow,
            GridBagConstraints().apply {
                gridx = 0
                gridy = tr
                gridwidth = 2
                fill = GridBagConstraints.HORIZONTAL
                insets = JBUI.insets(4, 4, 4, 8)
            },
        )
        tr++

        addSection(
            MyMessageBundle.message("dialog.defaults.section"),
            MyMessageBundle.message("dialog.defaults.section.hint"),
        )

        val defaultsRow = JPanel(FlowLayout(FlowLayout.LEFT, 16, 0))
        defaultsRow.add(inferCb)
        defaultsRow.add(
            JLabel(MyMessageBundle.message("dialog.entity.naming")).apply {
                toolTipText = MyMessageBundle.message("dialog.entity.naming.tooltip")
            },
        )
        defaultsRow.add(prefixCombo)
        top.add(
            defaultsRow,
            GridBagConstraints().apply {
                gridx = 0
                gridy = tr
                gridwidth = 2
                fill = GridBagConstraints.HORIZONTAL
                insets = JBUI.insets(4, 4, 4, 8)
            },
        )
        tr++

        addSection(
            MyMessageBundle.message("dialog.bc.section"),
            MyMessageBundle.message("dialog.bc.section.hint"),
        )
        top.add(
            JBScrollPane(bcPanel).apply { preferredSize = JBUI.size(600, 120) },
            GridBagConstraints().apply {
                gridx = 0
                gridy = tr
                gridwidth = 2
                weightx = 1.0
                fill = GridBagConstraints.BOTH
                insets = JBUI.insets(4, 4, 8, 8)
            },
        )
        tr++

        return top
    }

    private fun createPrefixesSelector(): JComponent {
        val panel = JPanel(BorderLayout(JBUI.scale(8), 0))
        panel.add(
            JBScrollPane(prefixesArea).apply { preferredSize = JBUI.size(520, 70) },
            BorderLayout.CENTER,
        )

        val addButton = JButton(MyMessageBundle.message("dialog.ddd.prefixes.add"))
        addButton.toolTipText = MyMessageBundle.message("dialog.ddd.prefixes.add.tooltip")
        addButton.addActionListener {
            addSelectedPathPrefixes()
        }
        panel.add(addButton, BorderLayout.EAST)
        return panel
    }

    private fun addSelectedPathPrefixes() {
        val descriptor = FileChooserDescriptor(
            true,
            true,
            false,
            false,
            false,
            true,
        )
            .withTitle(MyMessageBundle.message("dialog.ddd.prefixes.chooser.title"))
            .withDescription(MyMessageBundle.message("dialog.ddd.prefixes.chooser.description"))
            .withRoots(selectionRoots)
            .withShowFileSystemRoots(false)
            .withFileFilter { file -> file.isDirectory || file.extension.equals("php", ignoreCase = true) }
        descriptor.setForcedToUseIdeaFileChooser(true)

        val selectedFiles = FileChooser.chooseFiles(
            descriptor,
            project,
            fileToSelectForPrefixChooser(),
        )
        if (selectedFiles.isEmpty()) return

        val prefixes = DddPathPrefixes.parseLines(prefixesArea.text).toMutableList()
        val existing = prefixes.toMutableSet()
        for (file in selectedFiles) {
            val prefix = relativePrefix(file) ?: continue
            if (existing.add(prefix)) {
                prefixes.add(prefix)
            }
        }
        prefixesArea.text = prefixes.joinToString("\n")
    }

    private fun fileToSelectForPrefixChooser(): VirtualFile? {
        val firstPrefix = DddPathPrefixes.parseLines(prefixesArea.text).firstOrNull()
        if (firstPrefix != null) {
            for (root in selectionRoots) {
                val file = root.findFileByRelativePath(firstPrefix.trim().trim('/'))
                if (file != null) return file
            }
        }
        return selectionRoots.firstOrNull()
    }

    private fun relativePrefix(file: VirtualFile): String? {
        val root = selectionRoots.firstOrNull { root ->
            root == file || VfsUtil.isAncestor(root, file, false)
        } ?: return null
        return VfsUtil.getRelativePath(file, root, '/')?.trim('/')?.takeIf { it.isNotEmpty() }
    }

    private fun createClassTable() {
        tableModel = ClassTableModel()
        table = JBTable(tableModel)
        table.rowHeight = JBUI.scale(22)
        table.fillsViewportHeight = true
        table.autoCreateRowSorter = true
        table.emptyText.text = MyMessageBundle.message("dialog.no.classes")
        table.columnModel.getColumn(0).preferredWidth = JBUI.scale(48)
        table.columnModel.getColumn(1).preferredWidth = JBUI.scale(150)
        table.columnModel.getColumn(2).preferredWidth = JBUI.scale(150)
        table.columnModel.getColumn(3).preferredWidth = JBUI.scale(300)
        table.columnModel.getColumn(4).preferredWidth = JBUI.scale(110)
        table.columnModel.getColumn(5).preferredWidth = JBUI.scale(90)
        table.columnModel.getColumn(6).preferredWidth = JBUI.scale(72)
        table.columnModel.getColumn(7).preferredWidth = JBUI.scale(260)
        table.columnModel.getColumn(4).cellEditor = DefaultCellEditor(
            JComboBox(CmlClassKindOverride.entries.toTypedArray()),
        )
        table.columnModel.getColumn(7).cellEditor = ParentRootEditor()
        TableSpeedSearch.installOn(table) { value -> value?.toString().orEmpty() }
    }

    private fun effectiveKind(row: DialogClassRow): CmlClassKindOverride {
        if (row.scanned.isEnum) return CmlClassKindOverride.AUTO
        if (row.kindOverride != CmlClassKindOverride.AUTO) return row.kindOverride
        val pathLower = row.scanned.relativePathUnix.replace('\\', '/').lowercase()
        if (pathLower.contains("/valueobject/") || pathLower.contains("/valueobjects/") ||
            pathLower.contains("valueobject\\")
        ) {
            return CmlClassKindOverride.VALUE_OBJECT
        }
        if (row.scanned.simpleName.endsWith("ValueObject", ignoreCase = true)) {
            return CmlClassKindOverride.VALUE_OBJECT
        }
        return CmlClassKindOverride.ENTITY
    }

    private inner class ClassTableModel : AbstractTableModel() {
        override fun getRowCount(): Int = classRows.size
        override fun getColumnCount(): Int = 8
        override fun getColumnName(column: Int): String = when (column) {
            0 -> MyMessageBundle.message("dialog.col.include")
            1 -> MyMessageBundle.message("dialog.col.bc")
            2 -> MyMessageBundle.message("dialog.col.class")
            3 -> MyMessageBundle.message("dialog.col.fqn")
            4 -> MyMessageBundle.message("dialog.col.kind")
            5 -> MyMessageBundle.message("dialog.col.prefix")
            6 -> MyMessageBundle.message("dialog.col.root")
            7 -> MyMessageBundle.message("dialog.col.parent")
            else -> ""
        }

        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any? {
            val r = classRows[rowIndex]
            return when (columnIndex) {
                0 -> r.include
                1 -> r.scanned.rawBoundedContextKey
                2 -> r.scanned.simpleName
                3 -> r.scanned.fqn
                4 -> if (r.scanned.isEnum) "enum" else r.kindOverride
                5 -> r.namePrefix
                6 -> r.isRoot
                7 -> parentColumnText(r)
                else -> null
            }
        }

        override fun setValueAt(aValue: Any?, rowIndex: Int, columnIndex: Int) {
            val r = classRows[rowIndex]
            when (columnIndex) {
                0 -> r.include = aValue as Boolean
                4 -> {
                    r.kindOverride = aValue as? CmlClassKindOverride
                        ?: CmlClassKindOverride.fromName(aValue?.toString())
                    if (effectiveKind(r) == CmlClassKindOverride.VALUE_OBJECT) {
                        r.isRoot = false
                        r.parentRootFqn = ""
                    }
                }
                5 -> r.namePrefix = aValue?.toString().orEmpty()
                6 -> {
                    if (effectiveKind(r) == CmlClassKindOverride.VALUE_OBJECT) return
                    r.isRoot = aValue as Boolean
                    if (r.isRoot) r.parentRootFqn = ""
                }
                7 -> {
                    if (!multipleRootsInBc(r.scanned.rawBoundedContextKey)) return
                    r.parentRootFqn = aValue?.toString() ?: ""
                }
            }
            fireTableRowsUpdated(rowIndex, rowIndex)
            if (columnIndex == 4 || columnIndex == 6) {
                fireTableDataChanged()
            }
        }

        override fun getColumnClass(columnIndex: Int): Class<*> = when (columnIndex) {
            0, 6 -> java.lang.Boolean::class.java
            else -> String::class.java
        }

        override fun isCellEditable(rowIndex: Int, columnIndex: Int): Boolean {
            val r = classRows[rowIndex]
            val raw = r.scanned.rawBoundedContextKey
            if (bcInclude[raw]?.isSelected == false) {
                return columnIndex == 0
            }
            if (!r.include && columnIndex != 0) return false
            if (r.scanned.isEnum) {
                return when (columnIndex) {
                    0 -> true
                    5 -> true
                    7 -> multipleRootsInBc(raw)
                    else -> false
                }
            }
            val isValueObject = effectiveKind(r) == CmlClassKindOverride.VALUE_OBJECT
            return when (columnIndex) {
                0 -> true
                4 -> true
                5 -> true
                6 -> !isValueObject
                7 -> !r.isRoot && multipleRootsInBc(raw)
                else -> false
            }
        }
    }

    /** More than one checked aggregate root in this bounded context → user must assign parent per class. */
    private fun multipleRootsInBc(rawBoundedContextKey: String): Boolean {
        if (bcInclude[rawBoundedContextKey]?.isSelected != true) return false
        val n = classRows.count {
            it.scanned.rawBoundedContextKey == rawBoundedContextKey &&
                it.include &&
                it.isRoot
        }
        return n > 1
    }

    private fun parentColumnText(r: DialogClassRow): String {
        if (r.isRoot) return ""
        if (!multipleRootsInBc(r.scanned.rawBoundedContextKey)) {
            return MyMessageBundle.message("dialog.parent.auto")
        }
        return r.parentRootFqn
    }

    private inner class ParentRootEditor : DefaultCellEditor(JComboBox<String>()) {
        init {
            clickCountToStart = 2
        }

        override fun getTableCellEditorComponent(
            table: JTable?,
            value: Any?,
            isSelected: Boolean,
            row: Int,
            column: Int,
        ): java.awt.Component {
            @Suppress("UNCHECKED_CAST")
            val combo = editorComponent as JComboBox<String>
            combo.removeAllItems()
            combo.addItem("")
            val modelRow = table?.convertRowIndexToModel(row) ?: row
            val r = classRows[modelRow]
            val bc = r.scanned.rawBoundedContextKey
            val roots = classRows.filter {
                it.scanned.rawBoundedContextKey == bc &&
                    it.isRoot &&
                    it.include &&
                    bcInclude[bc]?.isSelected == true
            }
            for (root in roots) {
                combo.addItem(root.scanned.fqn)
            }
            combo.selectedItem = value?.toString() ?: ""
            return combo
        }
    }

    private fun readScanParametersFromUi(): ScanParameters {
        val prefixes = DddPathPrefixes.parseLines(prefixesArea.text)
        val strategy = groupingCombo.selectedItem as BoundedContextGroupingStrategy
        val depth = depthSpinner.value as Int
        return ScanParameters(dddPathPrefixes = prefixes, groupingStrategy = strategy, namespaceGroupingDepth = depth)
    }

    private fun runRefreshScan() {
        scanParameters = readScanParametersFromUi()
        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            MyMessageBundle.message("dialog.rescan.title"),
            true,
        ) {
            lateinit var newRows: List<ScannedClassRow>

            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                newRows = ReadAction.nonBlocking<List<ScannedClassRow>> {
                    onRescan(scanParameters)
                }.inSmartMode(project).wrapProgress(indicator).expireWith(project).executeSynchronously()
            }

            override fun onSuccess() {
                populateClassRows(newRows)
            }
        })
    }

    override fun doOKAction() {
        if (::table.isInitialized && table.isEditing) {
            table.cellEditor?.stopCellEditing()
        }
        scanParameters = readScanParametersFromUi()
        if (doValidate() != null) return
        resultChoices = collectChoices()
        super.doOKAction()
    }

    override fun doValidate(): ValidationInfo? {
        for (r in classRows) {
            if (!r.include) continue
            val raw = r.scanned.rawBoundedContextKey
            if (bcInclude[raw]?.isSelected != true) continue
            if (r.isRoot) continue
            if (!multipleRootsInBc(raw)) continue
            val p = r.parentRootFqn.trim()
            if (p.isEmpty()) {
                return ValidationInfo(
                    MyMessageBundle.message("dialog.error.parent.missing", r.scanned.fqn),
                    table,
                )
            }
            val parent = classRows.firstOrNull { it.scanned.fqn == p }
            if (parent == null || !parent.isRoot || !parent.include) {
                return ValidationInfo(
                    MyMessageBundle.message("dialog.error.parent.invalid", p),
                    table,
                )
            }
            if (parent.scanned.rawBoundedContextKey != raw) {
                return ValidationInfo(
                    MyMessageBundle.message("dialog.error.parent.bc"),
                    table,
                )
            }
        }
        return null
    }

    private fun collectChoices(): ContextMapGenerationChoices {
        val bcIn = bcInclude.mapValues { it.value.isSelected }
        val bcNames = bcNameField.mapValues { it.value.text }
        val classIn = classRows.associate { it.scanned.fqn to it.include }
        val roots = classRows.associate { it.scanned.fqn to it.isRoot }
        val kindOverrides = classRows.associate { it.scanned.fqn to it.kindOverride }
        val prefixes = classRows
            .associate { it.scanned.fqn to it.namePrefix.trim() }
            .filterValues { it.isNotEmpty() }
        val parents = classRows
            .filter { !it.isRoot && it.include }
            .associate { it.scanned.fqn to it.parentRootFqn.trim() }
            .filterValues { it.isNotEmpty() }
        return ContextMapGenerationChoices(
            bcIncluded = bcIn,
            bcDisplayName = bcNames,
            classIncluded = classIn,
            aggregateRoot = roots,
            entityParentRootFqn = parents,
            inferRelationships = inferCb.isSelected,
            prefixNamingMode = prefixCombo.selectedItem as PrefixNamingMode,
            kindOverride = kindOverrides,
            namePrefix = prefixes,
        )
    }

    fun scanParametersForBuild(): ScanParameters = scanParameters
}
