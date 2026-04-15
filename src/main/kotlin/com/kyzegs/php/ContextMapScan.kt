package com.kyzegs.php

import com.intellij.openapi.project.Project
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileVisitor
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import com.kyzegs.core.BoundedContextGrouper
import com.kyzegs.core.BoundedContextGroupingStrategy
import com.kyzegs.core.CmlClassKindOverride
import com.kyzegs.core.DddPathPrefixes
import com.kyzegs.core.PathAndFqnFilters
import com.kyzegs.core.PhpClassInfo
import com.kyzegs.core.PrefixNamingMode
import com.kyzegs.settings.PhpContextMapperSettings
import com.jetbrains.php.lang.psi.PhpFile
import com.jetbrains.php.lang.psi.elements.PhpClass
import java.nio.file.Paths

data class ScanParameters(
    val dddPathPrefixes: List<String>,
    val groupingStrategy: BoundedContextGroupingStrategy,
    val namespaceGroupingDepth: Int,
)

data class ScannedClassRow(
    val fqn: String,
    val simpleName: String,
    val relativePathUnix: String,
    /** Raw grouping key before collision sanitization (used to bucket bounded contexts in the dialog). */
    val rawBoundedContextKey: String,
    val isEnum: Boolean,
)

data class ContextMapGenerationChoices(
    /** Raw BC key -> include this bounded context in the map. */
    val bcIncluded: Map<String, Boolean>,
    /** Raw BC key -> CML bounded context name (sanitized on use if needed). */
    val bcDisplayName: Map<String, String>,
    val classIncluded: Map<String, Boolean>,
    val aggregateRoot: Map<String, Boolean>,
    /** Entity FQN -> aggregate root FQN (same BC). */
    val entityParentRootFqn: Map<String, String>,
    val inferRelationships: Boolean,
    val prefixNamingMode: PrefixNamingMode,
    val kindOverride: Map<String, CmlClassKindOverride> = emptyMap(),
    val namePrefix: Map<String, String> = emptyMap(),
)

internal object ContextMapScan {

    fun collectPhpClasses(
        project: Project,
        selectionRoots: List<VirtualFile>,
        settings: PhpContextMapperSettings,
        scanParameters: ScanParameters,
    ): LinkedHashMap<String, PhpClass> {
        val state = settings.state
        val excludedSegments = PathAndFqnFilters.parseSegmentSet(state.excludedFolderSegmentsText)
        val includedSegments = PathAndFqnFilters.parseSegmentSet(state.includedFolderSegmentsText)
        val excludedGlobs = PathAndFqnFilters.parseLines(state.excludedPathGlobsText)
        val includedGlobs = PathAndFqnFilters.parseLines(state.includedPathGlobsText)
        val includeRegex = PathAndFqnFilters.compileRegex(state.includeFqnRegex)
        val excludeRegex = PathAndFqnFilters.compileRegex(state.excludeFqnRegex)
        val dddPrefixes = scanParameters.dddPathPrefixes

        val collected = LinkedHashMap<String, PhpClass>()
        for (root in selectionRoots) {
            ProgressManager.checkCanceled()
            if (!root.isDirectory) continue
            val nioRoot = Paths.get(root.path)
            for (phpFile in collectPhpFiles(root)) {
                ProgressManager.checkCanceled()
                val relative = VfsUtil.getRelativePath(phpFile, root, '/') ?: continue
                if (dddPrefixes.isNotEmpty() && !DddPathPrefixes.passes(relative, dddPrefixes)) {
                    continue
                }
                if (!PathAndFqnFilters.passesFolderSegmentRules(relative, includedSegments, excludedSegments)) {
                    continue
                }
                if (!PathAndFqnFilters.passesGlobRules(relative, includedGlobs, excludedGlobs, nioRoot)) {
                    continue
                }
                val psiFile = PsiManager.getInstance(project).findFile(phpFile) as? PhpFile ?: continue
                for (phpClass in PsiTreeUtil.findChildrenOfType(psiFile, PhpClass::class.java)) {
                    ProgressManager.checkCanceled()
                    if (phpClass.isAnonymous || phpClass.isTrait) continue
                    val fqn = phpClass.fqn ?: continue
                    if (!PathAndFqnFilters.passesFqnRegex(fqn, includeRegex, excludeRegex)) continue
                    collected[fqn] = phpClass
                }
            }
        }
        return collected
    }

    fun buildScannedRows(
        collected: Map<String, PhpClass>,
        selectionRoots: List<VirtualFile>,
        scanParameters: ScanParameters,
    ): List<ScannedClassRow> {
        val directoryRoots = selectionRoots.filter { it.isDirectory }
        val rows = mutableListOf<ScannedClassRow>()
        for ((fqn, phpClass) in collected.entries.sortedBy { it.key }) {
            ProgressManager.checkCanceled()
            val vf = phpClass.containingFile.virtualFile
            val root = directoryRoots.firstOrNull { VfsUtil.isAncestor(it, vf, false) } ?: continue
            val relative = VfsUtil.getRelativePath(vf, root, '/') ?: continue
            val info = PhpClassInfo(fqn = fqn, relativePathUnix = relative)
            val rawKey = BoundedContextGrouper.groupingKey(
                info,
                scanParameters.groupingStrategy,
                scanParameters.namespaceGroupingDepth,
            )
            rows.add(
                ScannedClassRow(
                    fqn = fqn,
                    simpleName = phpClass.name,
                    relativePathUnix = relative,
                    rawBoundedContextKey = rawKey,
                    isEnum = phpClass.isEnum,
                ),
            )
        }
        return rows
    }

    private fun collectPhpFiles(root: VirtualFile): List<VirtualFile> {
        val out = mutableListOf<VirtualFile>()
        VfsUtilCore.visitChildrenRecursively(root, object : VirtualFileVisitor<Any?>() {
            override fun visitFile(file: VirtualFile): Boolean {
                ProgressManager.checkCanceled()
                if (!file.isDirectory && file.extension?.equals("php", ignoreCase = true) == true) {
                    out.add(file)
                }
                return true
            }
        })
        return out
    }
}
