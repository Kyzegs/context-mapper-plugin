package com.kyzegs.file

import com.intellij.icons.AllIcons
import com.intellij.openapi.fileTypes.LanguageFileType
import javax.swing.Icon

object CmlFileType : LanguageFileType(CmlLanguage) {
    override fun getName(): String = "CML"

    override fun getDescription(): String = "Context Mapper DSL file"

    override fun getDefaultExtension(): String = "cml"

    override fun getIcon(): Icon = AllIcons.FileTypes.Text
}
