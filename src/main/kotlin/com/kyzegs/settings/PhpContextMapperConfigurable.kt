package com.kyzegs.settings

import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.ui.DialogPanel
import com.intellij.openapi.ui.ValidationInfo
import com.intellij.ui.dsl.builder.Align
import com.intellij.ui.dsl.builder.bindItem
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.columns
import com.intellij.ui.dsl.builder.panel
import com.intellij.ui.dsl.builder.rows
import com.kyzegs.MyMessageBundle
import com.kyzegs.core.PrefixNamingMode
import java.nio.file.FileSystems
import java.util.regex.PatternSyntaxException
import javax.swing.JTextArea
import javax.swing.JTextField

class PhpContextMapperConfigurable : BoundConfigurable(MyMessageBundle.message("settings.display.name")) {

    private val settings = PhpContextMapperSettings.getInstance()

    override fun createPanel(): DialogPanel {
        val state = settings.state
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
