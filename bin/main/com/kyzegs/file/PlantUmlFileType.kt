package com.kyzegs.file

import com.intellij.icons.AllIcons
import com.intellij.openapi.fileTypes.LanguageFileType
import javax.swing.Icon

object PlantUmlFileType : LanguageFileType(PlantUmlLanguage) {
    override fun getName(): String = "PlantUML"

    override fun getDescription(): String = "PlantUML diagram file"

    override fun getDefaultExtension(): String = "puml"

    override fun getIcon(): Icon = AllIcons.FileTypes.Text
}
