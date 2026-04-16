package com.kyzegs.generation

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.fileChooser.FileChooserFactory
import com.intellij.openapi.fileChooser.FileSaverDescriptor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectRootManager
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.PlatformUtils
import com.kyzegs.MyMessageBundle
import com.kyzegs.core.BoundedContextGroupingStrategy
import com.kyzegs.dialog.ContextMapGenerationDialog
import com.kyzegs.php.ContextMapGenerationChoices
import com.kyzegs.php.ContextMapCmlBuilder
import com.kyzegs.php.ContextMapScan
import com.kyzegs.php.ScanParameters
import com.kyzegs.php.ScannedClassRow
import com.kyzegs.settings.PhpContextMapperSettings
import java.nio.charset.StandardCharsets
import java.nio.file.Files

@Service(Service.Level.PROJECT)
class ContextMapGenerationService(private val project: Project) {

    fun generateFromRoots(roots: List<VirtualFile>) {
        if (!PlatformUtils.isPhpStorm()) {
            notify(MyMessageBundle.message("notification.phpstorm.only"), NotificationType.WARNING)
            return
        }
        if (roots.none { it.isDirectory }) return

        val settings = PhpContextMapperSettings.getInstance()
        val initialScan = ScanParameters(
            dddPathPrefixes = emptyList(),
            groupingStrategy = BoundedContextGroupingStrategy.PER_NAMESPACE_SEGMENT,
            namespaceGroupingDepth = 2,
        )

        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            MyMessageBundle.message("action.scan.title"),
            true,
        ) {
            private var scannedRows: List<ScannedClassRow> = emptyList()

            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                scannedRows = scanRows(roots, settings, initialScan, indicator)
            }

            override fun onSuccess() {
                openGenerationDialog(roots, settings, initialScan, scannedRows)
            }

            override fun onCancel() {
                notify(MyMessageBundle.message("notification.scan.cancelled"), NotificationType.INFORMATION)
            }

            override fun onThrowable(error: Throwable) {
                notify(error.message ?: error.toString(), NotificationType.ERROR)
            }
        })
    }

    private fun openGenerationDialog(
        roots: List<VirtualFile>,
        settings: PhpContextMapperSettings,
        initialScan: ScanParameters,
        scannedRows: List<ScannedClassRow>,
    ) {
        val dialog = ContextMapGenerationDialog(
            project,
            scannedRows,
            initialScan,
            settings,
            onRescan = { params ->
                scanRows(roots, settings, params, ProgressManager.getInstance().progressIndicator)
            },
        )
        if (!dialog.showAndGet()) return

        val choices = dialog.resultChoices ?: return
        val scanParams = dialog.scanParametersForBuild()
        settings.state.inferRelationships = choices.inferRelationships
        settings.state.prefixNamingModeName = choices.prefixNamingMode.name

        ProgressManager.getInstance().run(object : Task.Backgroundable(
            project,
            MyMessageBundle.message("action.progress.title"),
            true,
        ) {
            private var cmlText: String = ""

            override fun run(indicator: ProgressIndicator) {
                indicator.isIndeterminate = true
                cmlText = buildCmlText(roots, settings, scanParams, choices, indicator)
            }

            override fun onSuccess() {
                promptSaveAndOpen(cmlText)
            }

            override fun onCancel() {
                notify(MyMessageBundle.message("notification.generation.cancelled"), NotificationType.INFORMATION)
            }

            override fun onThrowable(error: Throwable) {
                notify(error.message ?: error.toString(), NotificationType.ERROR)
            }
        })
    }

    private fun scanRows(
        roots: List<VirtualFile>,
        settings: PhpContextMapperSettings,
        scanParameters: ScanParameters,
        indicator: ProgressIndicator?,
    ): List<ScannedClassRow> {
        var action = ReadAction.nonBlocking<List<ScannedClassRow>> {
            ProgressManager.checkCanceled()
            val collected = ContextMapScan.collectPhpClasses(project, roots, settings, scanParameters)
            ContextMapScan.buildScannedRows(collected, roots, scanParameters)
        }.inSmartMode(project).expireWith(project)

        if (indicator != null) {
            action = action.wrapProgress(indicator)
        }
        return action.executeSynchronously()
    }

    private fun buildCmlText(
        roots: List<VirtualFile>,
        settings: PhpContextMapperSettings,
        scanParameters: ScanParameters,
        choices: ContextMapGenerationChoices,
        indicator: ProgressIndicator?,
    ): String {
        var action = ReadAction.nonBlocking<String> {
            ProgressManager.checkCanceled()
            ContextMapCmlBuilder.buildCmlText(project, roots, settings, scanParameters, choices)
        }.inSmartMode(project).expireWith(project)

        if (indicator != null) {
            action = action.wrapProgress(indicator)
        }
        return action.executeSynchronously()
    }

    private fun promptSaveAndOpen(text: String) {
        val descriptor = FileSaverDescriptor(
            MyMessageBundle.message("action.save.title"),
            MyMessageBundle.message("action.save.description"),
        )
        val dialog = FileChooserFactory.getInstance().createSaveFileDialog(descriptor, project)
        val suggestedDir = project.basePath?.let { LocalFileSystem.getInstance().findFileByPath(it) }
            ?: ProjectRootManager.getInstance(project).contentRoots.firstOrNull()
        val wrapper = dialog.save(suggestedDir, "context-map.cml") ?: return
        val ioFile = wrapper.file
        try {
            Files.createDirectories(ioFile.toPath().parent)
            Files.writeString(ioFile.toPath(), text, StandardCharsets.UTF_8)
        } catch (ex: Exception) {
            Messages.showErrorDialog(
                project,
                ex.message ?: ex.toString(),
                MyMessageBundle.message("action.save.error.title"),
            )
            return
        }

        val vf = LocalFileSystem.getInstance().refreshAndFindFileByIoFile(ioFile)
        if (vf != null) {
            FileEditorManager.getInstance(project).openFile(vf, true)
            notifyGeneratedCml(vf, ioFile.name)
        } else {
            notify(MyMessageBundle.message("notification.generation.saved.no.open", ioFile.name), NotificationType.WARNING)
        }
    }

    private fun notifyGeneratedCml(file: VirtualFile, fileName: String) {
        val notification = NotificationGroupManager.getInstance()
            .getNotificationGroup(NOTIFICATION_GROUP_ID)
            .createNotification(
                MyMessageBundle.message("notification.generation.saved", fileName),
                NotificationType.INFORMATION,
            )
        notification.addAction(
            NotificationAction.createSimpleExpiring(MyMessageBundle.message("notification.action.generate.puml")) {
                CmlDiagramGenerationService.getInstance(project).generatePlantUml(listOf(file))
            },
        )
        notification.addAction(
            NotificationAction.createSimpleExpiring(MyMessageBundle.message("notification.action.generate.puml.svg")) {
                CmlDiagramGenerationService.getInstance(project).generatePlantUml(listOf(file), renderSvg = true)
            },
        )
        notification.notify(project)
    }

    private fun notify(content: String, type: NotificationType) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup(NOTIFICATION_GROUP_ID)
            .createNotification(content, type)
            .notify(project)
    }

    companion object {
        const val NOTIFICATION_GROUP_ID = "PHP Context Mapper"

        fun getInstance(project: Project): ContextMapGenerationService =
            project.getService(ContextMapGenerationService::class.java)
    }
}
