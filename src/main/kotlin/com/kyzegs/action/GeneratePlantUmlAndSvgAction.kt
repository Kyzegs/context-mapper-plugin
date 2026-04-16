package com.kyzegs.action

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.kyzegs.MyMessageBundle
import com.kyzegs.generation.CmlDiagramGenerationService

class GeneratePlantUmlAndSvgAction : AnAction() {

    init {
        templatePresentation.text = MyMessageBundle.message("action.generate.puml.svg")
        templatePresentation.description = MyMessageBundle.message("action.generate.puml.svg.description")
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = e.project != null && DiagramActionFiles.cmlFiles(e).isNotEmpty()
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        CmlDiagramGenerationService.getInstance(project).generatePlantUml(
            DiagramActionFiles.cmlFiles(e),
            renderSvg = true,
        )
    }
}
