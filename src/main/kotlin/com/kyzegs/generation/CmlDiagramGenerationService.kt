package com.kyzegs.generation

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.kyzegs.MyMessageBundle
import java.nio.file.Path

@Service(Service.Level.PROJECT)
class CmlDiagramGenerationService(private val project: Project) {

    fun generatePlantUml(cmlFiles: List<VirtualFile>) {
        val files = cmlFiles.filter { !it.isDirectory && CmlDiagramPaths.isCmlFileName(it.name) }
        if (files.isEmpty()) return
        saveDocuments(files)

        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            MyMessageBundle.message("diagram.progress.generate.puml"),
            true,
        ) {
            private var pumlFiles: List<Path> = emptyList()

            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                pumlFiles = files.flatMap { file ->
                    ProgressManager.checkCanceled()
                    val cmlPath = Path.of(file.path)
                    val outputDir = CmlDiagramPaths.outputDir(project.basePath, cmlPath)
                    CmlPlantUmlGenerator.generate(cmlPath, outputDir)
                }
            }

            override fun onSuccess() {
                val opened = openFirst(pumlFiles)
                refresh(pumlFiles)
                notify(
                    MyMessageBundle.message("notification.diagram.puml.generated", pumlFiles.size),
                    if (opened) NotificationType.INFORMATION else NotificationType.WARNING,
                )
            }

            override fun onCancel() {
                notify(MyMessageBundle.message("notification.diagram.cancelled"), NotificationType.INFORMATION)
            }

            override fun onThrowable(error: Throwable) {
                notify(error.message ?: error.toString(), NotificationType.ERROR)
            }
        })
    }

    private fun saveDocuments(files: List<VirtualFile>) {
        val save = {
            val manager = FileDocumentManager.getInstance()
            files.forEach { file ->
                manager.getDocument(file)?.let(manager::saveDocument)
            }
        }
        val application = ApplicationManager.getApplication()
        if (application.isDispatchThread) {
            save()
        } else {
            application.invokeAndWait(save)
        }
    }

    private fun refresh(paths: List<Path>) {
        val fs = LocalFileSystem.getInstance()
        for (path in paths) {
            fs.refreshAndFindFileByIoFile(path.toFile())
        }
    }

    private fun openFirst(paths: List<Path>): Boolean {
        val first = paths.firstOrNull() ?: return false
        val vf = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(first.toFile()) ?: return false
        FileEditorManager.getInstance(project).openFile(vf, true)
        return true
    }

    private fun notify(content: String, type: NotificationType) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup(ContextMapGenerationService.NOTIFICATION_GROUP_ID)
            .createNotification(content, type)
            .notify(project)
    }

    companion object {
        fun getInstance(project: Project): CmlDiagramGenerationService =
            project.getService(CmlDiagramGenerationService::class.java)
    }
}
