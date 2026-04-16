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
import java.nio.file.Files
import java.nio.file.Path

@Service(Service.Level.PROJECT)
class CmlDiagramGenerationService(private val project: Project) {

    fun generatePlantUml(cmlFiles: List<VirtualFile>, renderSvg: Boolean = false) {
        val files = cmlFiles.filter { !it.isDirectory && CmlDiagramPaths.isCmlFileName(it.name) }
        if (files.isEmpty()) return
        saveDocuments(files)

        val title = if (renderSvg) {
            MyMessageBundle.message("diagram.progress.generate.puml.svg")
        } else {
            MyMessageBundle.message("diagram.progress.generate.puml")
        }
        ProgressManager.getInstance().run(object : Task.Backgroundable(project, title, true) {
            private var pumlFiles: List<Path> = emptyList()
            private var svgFiles: List<Path> = emptyList()

            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                pumlFiles = files.flatMap { file ->
                    ProgressManager.checkCanceled()
                    val cmlPath = Path.of(file.path)
                    val outputDir = CmlDiagramPaths.outputDir(project.basePath, cmlPath)
                    CmlPlantUmlGenerator.generate(cmlPath, outputDir)
                }
                if (renderSvg) {
                    svgFiles = pumlFiles.flatMap { puml ->
                        ProgressManager.checkCanceled()
                        PlantUmlSvgRenderer.renderFile(puml)
                    }
                }
            }

            override fun onSuccess() {
                val opened = if (svgFiles.isNotEmpty()) openFirst(svgFiles) else openFirst(pumlFiles)
                refresh(pumlFiles + svgFiles)
                val message = if (renderSvg) {
                    MyMessageBundle.message("notification.diagram.puml.svg.generated", pumlFiles.size, svgFiles.size)
                } else {
                    MyMessageBundle.message("notification.diagram.puml.generated", pumlFiles.size)
                }
                notify(message, if (opened) NotificationType.INFORMATION else NotificationType.WARNING)
            }

            override fun onCancel() {
                notify(MyMessageBundle.message("notification.diagram.cancelled"), NotificationType.INFORMATION)
            }

            override fun onThrowable(error: Throwable) {
                notify(error.message ?: error.toString(), NotificationType.ERROR)
            }
        })
    }

    fun generateSvg(plantUmlFiles: List<VirtualFile>) {
        val files = plantUmlFiles.filter { !it.isDirectory && CmlDiagramPaths.isPlantUmlFileName(it.name) }
        if (files.isEmpty()) return
        saveDocuments(files)

        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            MyMessageBundle.message("diagram.progress.generate.svg"),
            true,
        ) {
            private var svgFiles: List<Path> = emptyList()

            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                svgFiles = files.flatMap { file ->
                    ProgressManager.checkCanceled()
                    PlantUmlSvgRenderer.renderFile(Path.of(file.path))
                }
            }

            override fun onSuccess() {
                refresh(svgFiles)
                val opened = openFirst(svgFiles)
                notify(
                    MyMessageBundle.message("notification.diagram.svg.generated", svgFiles.size),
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

    fun previewSvg(cmlFiles: List<VirtualFile>, plantUmlFiles: List<VirtualFile>) {
        val cmls = cmlFiles.filter { !it.isDirectory && CmlDiagramPaths.isCmlFileName(it.name) }
        val plantUmls = plantUmlFiles.filter { !it.isDirectory && CmlDiagramPaths.isPlantUmlFileName(it.name) }
        if (cmls.isEmpty() && plantUmls.isEmpty()) return
        saveDocuments(cmls + plantUmls)

        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            MyMessageBundle.message("preview.progress.svg"),
            true,
        ) {
            private var svgFiles: List<Path> = emptyList()

            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                val fromCml = cmls.flatMap { file ->
                    ProgressManager.checkCanceled()
                    val cmlPath = Path.of(file.path)
                    val outputDir = previewDirectory("cml-svg", cmlPath).resolve(CmlDiagramPaths.GENERATED_DIR_NAME)
                    deletePreviousGeneratedPlantUml(outputDir, cmlPath)
                    CmlPlantUmlGenerator.generate(cmlPath, outputDir).flatMap { puml ->
                        ProgressManager.checkCanceled()
                        PlantUmlSvgRenderer.renderFile(puml)
                    }
                }
                val fromPlantUml = plantUmls.flatMap { file ->
                    ProgressManager.checkCanceled()
                    val pumlPath = Path.of(file.path)
                    val outputDir = previewDirectory("svg", pumlPath)
                    deletePreviousPreviewSvg(outputDir, pumlPath)
                    PlantUmlSvgRenderer.renderFile(pumlPath, outputDir)
                }
                svgFiles = fromCml + fromPlantUml
            }

            override fun onSuccess() {
                if (svgFiles.isEmpty()) {
                    notify(MyMessageBundle.message("notification.preview.svg.none"), NotificationType.WARNING)
                    return
                }
                val openedCount = openAll(svgFiles)
                notify(
                    MyMessageBundle.message("notification.preview.svg.opened", openedCount, svgFiles.size),
                    if (openedCount == svgFiles.size) NotificationType.INFORMATION else NotificationType.WARNING,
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

    private fun previewDirectory(kind: String, sourcePath: Path): Path {
        val projectKey = (project.basePath ?: project.name).ifBlank { "project" }
        val projectName = project.name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "project" }
        val projectHash = Integer.toHexString(projectKey.hashCode())
        val sourceHash = Integer.toHexString(sourcePath.toAbsolutePath().normalize().toString().hashCode())
        return Path.of(
            System.getProperty("java.io.tmpdir"),
            "php-context-mapper-preview",
            "$projectName-$projectHash",
            kind,
            sourceHash,
        ).toAbsolutePath().normalize().also(Files::createDirectories)
    }

    private fun deletePreviousGeneratedPlantUml(outputDir: Path, cmlPath: Path) {
        val previous = CmlDiagramPaths.generatedPlantUmlFiles(outputDir, cmlPath)
        for (path in previous) {
            Files.deleteIfExists(path)
        }
    }

    private fun deletePreviousPreviewSvg(outputDir: Path, pumlPath: Path) {
        if (!Files.isDirectory(outputDir)) return
        val fileName = pumlPath.fileName.toString()
        val baseName = fileName.substringBeforeLast('.', fileName)
        Files.list(outputDir).use { stream ->
            stream
                .filter { Files.isRegularFile(it) }
                .filter { it.fileName.toString().startsWith(baseName) }
                .filter { it.fileName.toString().endsWith(".svg", ignoreCase = true) }
                .forEach { Files.deleteIfExists(it) }
        }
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

    private fun openAll(paths: List<Path>): Int {
        val editorManager = FileEditorManager.getInstance(project)
        val fs = LocalFileSystem.getInstance()
        var opened = 0
        for (path in paths) {
            val vf = fs.refreshAndFindFileByIoFile(path.toFile()) ?: continue
            editorManager.openFile(vf, true)
            opened++
        }
        return opened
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
