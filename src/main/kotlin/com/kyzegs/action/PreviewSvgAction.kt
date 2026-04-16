package com.kyzegs.action

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.kyzegs.MyMessageBundle
import com.kyzegs.generation.CmlDiagramGenerationService

class PreviewSvgAction : AnAction() {

    init {
        templatePresentation.text = MyMessageBundle.message("action.preview.svg")
        templatePresentation.description = MyMessageBundle.message("action.preview.svg.description")
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val hasPreviewableFiles = DiagramActionFiles.cmlFiles(e).isNotEmpty() ||
            DiagramActionFiles.plantUmlFiles(e).isNotEmpty()
        e.presentation.isEnabledAndVisible = e.project != null && hasPreviewableFiles
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        CmlDiagramGenerationService.getInstance(project).previewSvg(
            cmlFiles = DiagramActionFiles.cmlFiles(e),
            plantUmlFiles = DiagramActionFiles.plantUmlFiles(e),
        )
    }
}
