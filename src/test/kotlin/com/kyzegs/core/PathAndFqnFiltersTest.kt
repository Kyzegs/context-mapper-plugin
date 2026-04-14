package com.kyzegs.core

import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PathAndFqnFiltersTest {

    @Test
    fun folderSegmentsExcludeVendor() {
        assertFalse(
            PathAndFqnFilters.passesFolderSegmentRules(
                "vendor/acme/Foo.php",
                includedSegments = emptySet(),
                excludedSegments = setOf("vendor"),
            ),
        )
        assertTrue(
            PathAndFqnFilters.passesFolderSegmentRules(
                "src/Orders/Order.php",
                includedSegments = emptySet(),
                excludedSegments = setOf("vendor"),
            ),
        )
    }

    @Test
    fun folderSegmentsIncludeRequiresMatch() {
        assertFalse(
            PathAndFqnFilters.passesFolderSegmentRules(
                "src/Foo.php",
                includedSegments = setOf("Module"),
                excludedSegments = emptySet(),
            ),
        )
        assertTrue(
            PathAndFqnFilters.passesFolderSegmentRules(
                "src/Module/Foo.php",
                includedSegments = setOf("Module"),
                excludedSegments = emptySet(),
            ),
        )
    }

    @Test
    fun fqnRegexExcludeTestsNamespace() {
        val exclude = PathAndFqnFilters.compileRegex("Tests")!!
        assertFalse(
            PathAndFqnFilters.passesFqnRegex("Vendor\\Tests\\Foo", includePattern = null, excludePattern = exclude),
        )
        assertTrue(
            PathAndFqnFilters.passesFqnRegex("App\\Domain\\Foo", includePattern = null, excludePattern = exclude),
        )
    }

    @Test
    fun fqnRegexIncludeDomain() {
        val include = PathAndFqnFilters.compileRegex("Domain")!!
        assertTrue(
            PathAndFqnFilters.passesFqnRegex("App\\Domain\\Foo", includePattern = include, excludePattern = null),
        )
        assertFalse(
            PathAndFqnFilters.passesFqnRegex("App\\Ui\\Foo", includePattern = include, excludePattern = null),
        )
    }

    @Test
    fun globExcludeTestsDirectory() {
        val root = Paths.get("project-root")
        assertFalse(
            PathAndFqnFilters.passesGlobRules(
                "tests/Unit/Foo.php",
                includedGlobs = emptyList(),
                excludedGlobs = listOf("**/tests/**"),
                selectionRoot = root,
            ),
        )
    }
}
