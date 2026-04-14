package com.kyzegs.php

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.kyzegs.cml.CmlAggregate
import com.kyzegs.cml.CmlBoundedContext
import com.kyzegs.cml.CmlDocument
import com.kyzegs.cml.CmlDomainKind
import com.kyzegs.cml.CmlEntity
import com.kyzegs.cml.CmlIdentifier
import com.kyzegs.cml.CmlRelationship
import com.kyzegs.cml.CmlWriter
import com.kyzegs.core.AggregateNaming
import com.kyzegs.core.BoundedContextGrouper
import com.kyzegs.core.PhpClassInfo
import com.kyzegs.core.PrefixNamingMode
import com.kyzegs.settings.PhpContextMapperSettings
import com.jetbrains.php.lang.psi.elements.PhpClass

internal object ContextMapCmlBuilder {

    fun buildCmlText(
        project: Project,
        selectionRoots: List<VirtualFile>,
        settings: PhpContextMapperSettings,
        scanParameters: ScanParameters,
        choices: ContextMapGenerationChoices,
    ): String {
        val collected = ContextMapScan.collectPhpClasses(project, selectionRoots, settings, scanParameters)
        val doc = buildDocument(project, selectionRoots, collected, scanParameters, choices)
        return CmlWriter.render(doc)
    }

    private fun buildDocument(
        project: Project,
        selectionRoots: List<VirtualFile>,
        collected: Map<String, PhpClass>,
        scanParameters: ScanParameters,
        choices: ContextMapGenerationChoices,
    ): CmlDocument {
        val scannedRows = ContextMapScan.buildScannedRows(collected, selectionRoots, scanParameters)
        val fqnToRawBc = scannedRows.associate { it.fqn to it.rawBoundedContextKey }
        val fqnToRelative = scannedRows.associate { it.fqn to it.relativePathUnix }

        val rawKeys = scannedRows.map { it.rawBoundedContextKey }.toSet()
        val displayBcByRaw = sanitizeBoundedContextDisplayNames(rawKeys, choices)

        val exportFqns = collected.keys.filter { fqn ->
            val raw = fqnToRawBc[fqn] ?: return@filter false
            choices.bcIncluded[raw] != false && choices.classIncluded[fqn] != false
        }.toSet()

        if (exportFqns.isEmpty()) {
            return CmlDocument(boundedContexts = emptyList(), relationships = emptyList())
        }

        val fqnToDisplayBc = LinkedHashMap<String, String>()
        for (fqn in exportFqns) {
            val raw = fqnToRawBc[fqn] ?: continue
            fqnToDisplayBc[fqn] = displayBcByRaw[raw] ?: CmlIdentifier.sanitize(raw)
        }

        val relationships = LinkedHashSet<Pair<String, String>>()
        if (choices.inferRelationships) {
            for (fqn in exportFqns) {
                val phpClass = collected[fqn] ?: continue
                val fromBc = fqnToDisplayBc[fqn] ?: continue
                for (target in PhpReferenceCollector.referencedPhpClasses(phpClass, project)) {
                    val tf = target.fqn ?: continue
                    if (tf !in exportFqns) continue
                    val toBc = fqnToDisplayBc[tf] ?: continue
                    if (fromBc == toBc) continue
                    relationships.add(fromBc to toBc)
                }
            }
        }

        val relList = relationships.sortedWith(compareBy({ it.first }, { it.second })).mapIndexed { idx, p ->
            CmlRelationship(
                customerContext = p.first,
                supplierContext = p.second,
                name = CmlIdentifier.relationshipName(p.first, p.second, idx + 1),
            )
        }

        val displayBcs = fqnToDisplayBc.values.distinct().sorted()
        val aggregatesByBc = LinkedHashMap<String, MutableList<CmlAggregate>>()

        for (dBc in displayBcs) {
            val fqnsInBc = exportFqns.filter { fqnToDisplayBc[it] == dBc }
            val rootsInBc = fqnsInBc.filter { choices.aggregateRoot[it] == true }.sorted()
            val list = aggregatesByBc.getOrPut(dBc) { mutableListOf() }
            val usedAggNames = mutableSetOf<String>()
            val singleRootMode = rootsInBc.size == 1

            for (rootFqn in rootsInBc) {
                val rootPhp = collected[rootFqn] ?: continue
                var aggName = CmlIdentifier.sanitize(rootPhp.name)
                var suffix = 2
                while (!usedAggNames.add(aggName)) {
                    aggName = "${CmlIdentifier.sanitize(rootPhp.name)}_$suffix"
                    suffix++
                }

                val memberFqns = linkedSetOf<String>()
                memberFqns.add(rootFqn)
                for (f in fqnsInBc) {
                    if (f == rootFqn) continue
                    if (choices.aggregateRoot[f] == true) continue
                    val belongs = when {
                        singleRootMode -> true
                        else -> choices.entityParentRootFqn[f] == rootFqn
                    }
                    if (belongs) {
                        memberFqns.add(f)
                    }
                }

                val entities = buildEntityList(
                    memberFqns = memberFqns,
                    rootFqn = rootFqn,
                    collected = collected,
                    fqnToRelative = fqnToRelative,
                    prefixMode = choices.prefixNamingMode,
                    project = project,
                    exportFqns = exportFqns,
                )
                if (entities.isNotEmpty()) {
                    list.add(CmlAggregate(name = aggName, entities = entities))
                }
            }
        }

        val boundedContexts = displayBcs.map { CmlBoundedContext(name = it, aggregates = aggregatesByBc[it].orEmpty()) }
        return CmlDocument(boundedContexts = boundedContexts, relationships = relList)
    }

    private fun sanitizeBoundedContextDisplayNames(
        rawKeys: Set<String>,
        choices: ContextMapGenerationChoices,
    ): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (raw in rawKeys.sorted()) {
            val custom = choices.bcDisplayName[raw]?.trim().orEmpty()
            val base = if (custom.isNotEmpty()) {
                CmlIdentifier.sanitize(custom)
            } else {
                BoundedContextGrouper.sanitizeBoundedContextName(raw)
            }
            var name = base
            var i = 2
            while (result.values.contains(name)) {
                name = "${base}_$i"
                i++
            }
            result[raw] = name
        }
        return result
    }

    private fun buildEntityList(
        memberFqns: Set<String>,
        rootFqn: String,
        collected: Map<String, PhpClass>,
        fqnToRelative: Map<String, String>,
        prefixMode: PrefixNamingMode,
        project: com.intellij.openapi.project.Project,
        exportFqns: Set<String>,
    ): List<CmlEntity> {
        val usedNames = mutableSetOf<String>()
        fun allocName(fqn: String, php: PhpClass): String {
            val info = PhpClassInfo(fqn, fqnToRelative[fqn] ?: "")
            val chosen = AggregateNaming.aggregateAndEntity(info, prefixMode).second
            var candidate = CmlIdentifier.sanitize(chosen)
            var i = 2
            while (!usedNames.add(candidate)) {
                candidate = "${CmlIdentifier.sanitize(chosen)}_$i"
                i++
            }
            return candidate
        }

        val names = memberFqns.associateWith { fqn -> allocName(fqn, collected[fqn]!!) }
        /** Superclass FQN (normalized) → CML entity name; only types in this aggregate get an `extends @` target. */
        val extendsTargetBySuperFqn = memberFqns.associate { fq -> canonicalPhpFqn(fq) to names[fq]!! }

        val out = mutableListOf<CmlEntity>()
        for (f in memberFqns.sorted()) {
            val php = collected[f] ?: continue
            val displayName = names[f] ?: continue
            val relative = fqnToRelative[f] ?: ""

            if (php.isEnum) {
                out.add(
                    CmlEntity(
                        name = displayName,
                        aggregateRoot = false,
                        domainKind = CmlDomainKind.ENUM,
                        enumValues = PhpCmlModelExtractor.enumCaseNames(php),
                    ),
                )
                continue
            }

            val rawKind = PhpCmlModelExtractor.domainKind(php, relative)
            val kind = if (f == rootFqn) CmlDomainKind.ENTITY else rawKind

            val fields = PhpCmlModelExtractor.fieldsForClass(php, project, exportFqns)
            val isRoot = f == rootFqn

            if (kind == CmlDomainKind.VALUE_OBJECT) {
                out.add(
                    CmlEntity(
                        name = displayName,
                        aggregateRoot = false,
                        domainKind = CmlDomainKind.VALUE_OBJECT,
                        fields = fields,
                    ),
                )
            } else {
                val sup = php.superClass
                var extendsRef: String? = null
                // Only extend supertypes that are entities in this aggregate. External bases (e.g. Doctrine
                // `Entity`) are omitted — otherwise we emit `extends @Entity_` (keyword escape) with no target.
                if (sup != null &&
                    !sup.isTrait &&
                    !sup.isInterface &&
                    !sup.isEnum &&
                    !isFrameworkInheritanceSuper(sup)
                ) {
                    extendsRef = extendsTargetBySuperFqn[canonicalPhpFqn(sup.fqn)]
                }
                out.add(
                    CmlEntity(
                        name = displayName,
                        aggregateRoot = isRoot,
                        domainKind = CmlDomainKind.ENTITY,
                        fields = fields,
                        abstract = php.isAbstract,
                        extendsRefName = extendsRef,
                    ),
                )
            }
        }
        return out
    }

    private fun canonicalPhpFqn(fq: String): String = fq.trimStart('\\')

    /** Supertypes that are framework markers, not aggregate-local domain inheritance. */
    private fun isFrameworkInheritanceSuper(sup: PhpClass): Boolean {
        val simple = sup.name
        if (simple == "AggregateRoot" || simple == "_Entity") return true
        val fqRaw = sup.fqn ?: return false
        val fq = canonicalPhpFqn(fqRaw)
        if (fq.endsWith("\\AggregateRoot")) return true
        if (fq.endsWith("\\_Entity")) return true
        if (simple == "Entity" && isDoctrineOrApiPlatformEntityMappingClass(fq)) return true
        return false
    }

    private fun isDoctrineOrApiPlatformEntityMappingClass(fq: String): Boolean =
        fq.contains("Doctrine\\ORM\\Mapping\\Entity") ||
            fq.contains("ApiPlatform\\Metadata\\Entity") ||
            fq.contains("ApiPlatform\\Core\\Annotation\\Entity")
}
