package com.kyzegs.action

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.PlatformUtils
import com.kyzegs.MyMessageBundle
import com.kyzegs.generation.ContextMapGenerationService

class GenerateContextMapAction : AnAction() {

    init {
        templatePresentation.text = MyMessageBundle.message("action.generate")
        templatePresentation.description = MyMessageBundle.message("action.generate.description")
    }

    override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

    override fun update(e: AnActionEvent) {
        val project = e.project
        val roots = collectDirectoryRoots(e)
        e.presentation.isEnabledAndVisible =
            project != null &&
            PlatformUtils.isPhpStorm() &&
            roots != null &&
            !DumbService.isDumb(project)
    }

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val roots = collectDirectoryRoots(e) ?: return
        ContextMapGenerationService.getInstance(project).generateFromRoots(roots)
    }

    private fun collectDirectoryRoots(e: AnActionEvent): List<VirtualFile>? {
        val files = e.getData(CommonDataKeys.VIRTUAL_FILE_ARRAY) ?: return null
        val dirs = files.filter { it.isDirectory }
        if (dirs.isNotEmpty()) return dirs
        val single = files.singleOrNull() ?: return null
        if (!single.isDirectory && single.extension.equals("php", ignoreCase = true)) {
            val parent = single.parent ?: return null
            return listOf(parent)
        }
        return null
    }
}
