package com.overboard3d

import com.overboard3d.updater.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun detectsNewerSemanticVersions() {
        assertTrue(UpdateManager.isNewerVersion("1.0.0", "v1.0.1"))
        assertTrue(UpdateManager.isNewerVersion("1.0.0", "v1.1.0"))
        assertTrue(UpdateManager.isNewerVersion("1.0.0", "v2.0.0"))
        assertTrue(UpdateManager.isNewerVersion("1.2", "v1.2.1"))
    }

    @Test
    fun ignoresSameOrOlderVersions() {
        assertFalse(UpdateManager.isNewerVersion("1.0.0", "v1.0.0"))
        assertFalse(UpdateManager.isNewerVersion("1.1.0", "v1.0.9"))
        assertFalse(UpdateManager.isNewerVersion("2.0.0", "1.9.9"))
    }

    @Test
    fun cleansGithubGeneratedReleaseNotes() {
        val raw = """
            ## What's Changed
            * feat(graphics): modern lighting by @Xlhoube in https://github.com/Xlhoube/Overboard3D/pull/1
            * fix: **water** shader
            
            **Full Changelog**: https://github.com/Xlhoube/Overboard3D/compare/v1.0.0...v1.1.0
        """.trimIndent()
        assertEquals(
            "• feat(graphics): modern lighting\n• fix: water shader",
            UpdateManager.cleanReleaseNotes(raw)
        )
    }

    @Test
    fun emptyOrOnlyBoilerplateNotesBecomeEmpty() {
        assertEquals("", UpdateManager.cleanReleaseNotes(""))
        assertEquals("", UpdateManager.cleanReleaseNotes("## What's Changed\n**Full Changelog**: https://x.y/z"))
    }

    @Test
    fun longNotesAreTruncatedAtLineBoundary() {
        val raw = (1..50).joinToString("\n") { "* item number $it with some text" }
        val cleaned = UpdateManager.cleanReleaseNotes(raw, maxChars = 100)
        assertTrue(cleaned.length <= 100)
        assertTrue(cleaned.lines().all { it.startsWith("• item number") && it.endsWith("text") })
    }}
