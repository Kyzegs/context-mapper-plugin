package com.kyzegs.action

import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.vfs.VirtualFile
import com.kyzegs.generation.CmlDiagramPaths

internal object DiagramActionFiles {
    fun cmlFiles(e: AnActionEvent): List<VirtualFile> =
        selectedFiles(e).filter { !it.isDirectory && CmlDiagramPaths.isCmlFileName(it.name) }

    fun plantUmlFiles(e: AnActionEvent): List<VirtualFile> =
        selectedFiles(e).filter { !it.isDirectory && CmlDiagramPaths.isPlantUmlFileName(it.name) }

    private fun selectedFiles(e: AnActionEvent): List<VirtualFile> {
        val array = e.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY)?.toList().orEmpty()
        if (array.isNotEmpty()) return array
        return e.getData(CommonDataKeys.VIRTUAL_FILE)?.let(::listOf).orEmpty()
    }
}
