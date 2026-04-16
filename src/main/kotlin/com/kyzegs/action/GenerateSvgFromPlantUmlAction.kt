package com.kyzegs.action

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.kyzegs.MyMessageBundle
import com.kyzegs.generation.CmlDiagramGenerationService

class GenerateSvgFromPlantUmlAction : AnAction() {

    init {
        templatePresentation.text = MyMessageBundle.message("action.generate.svg")
        templatePresentation.description = MyMessageBundle.message("action.generate.svg.description")
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = e.project != null && DiagramActionFiles.plantUmlFiles(e).isNotEmpty()
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        CmlDiagramGenerationService.getInstance(project).generateSvg(DiagramActionFiles.plantUmlFiles(e))
    }
}
