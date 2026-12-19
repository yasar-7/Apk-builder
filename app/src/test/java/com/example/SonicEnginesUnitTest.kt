package com.example

import com.example.engine.ProjectImporter
import com.example.engine.WorkflowGenerator
import com.example.security.SecureTokenStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class SonicEnginesUnitTest {

    @Test
    fun workflowValidator_detectsTabsAndLegacyActions() {
        val badYaml = "name: Test\non:\n\tpush:\njobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n      - uses: actions/checkout@v3\n      - uses: actions/upload-artifact@v3"
        val issues = WorkflowGenerator.validateYaml(badYaml)
        assertTrue(issues.any { it.contains("Tab character") })
        assertTrue(issues.any { it.contains("checkout") })
        assertTrue(issues.any { it.contains("upload-artifact") })
    }

    @Test
    fun workflowValidator_acceptsModernWorkflow() {
        val goodYaml = """
            name: Build
            on:
              workflow_dispatch:
            permissions:
              contents: read
            jobs:
              build:
                runs-on: ubuntu-latest
                steps:
                  - uses: actions/checkout@v4
                  - uses: actions/upload-artifact@v4
        """.trimIndent()
        val issues = WorkflowGenerator.validateYaml(goodYaml)
        assertTrue(issues.isEmpty())
    }

    @Test
    fun lineDiff_reportsAddedAndRemovedLines() {
        val diff = WorkflowGenerator.computeLineDiff("a\nb\n", "a\nc\n")
        assertTrue(diff.contains("- b"))
        assertTrue(diff.contains("+ c"))
        assertFalse(diff.contains("- a"))
    }

    @Test
    fun secretSanitizer_redactsTokens() {
        val sample = "Authorization: Bearer ghp_1234567890abcdefghijklmnop"
        val sanitized = SecureTokenStore.sanitizeStatic(sample)
        assertFalse(sanitized.contains("ghp_1234567890"))
        assertTrue(sanitized.contains("REDACTED"))
    }

    @Test
    fun projectRootDetector_findsNestedGradleRoot() {
        val tmp = createTempDirectory("sonic_root_test").toFile()
        try {
            val wrapper = File(tmp, "repo-main/android-app")
            wrapper.mkdirs()
            File(wrapper, "settings.gradle.kts").writeText("include(\":app\")")
            File(wrapper, "build.gradle.kts").writeText("")
            File(wrapper, "gradlew").writeText("#!/bin/sh")
            val (root, _) = ProjectImporter.detectProjectRoot(tmp)
            assertEquals(wrapper.canonicalPath, root.canonicalPath)
        } finally {
            tmp.deleteRecursively()
        }
    }
}
