package com.overboard3d

import com.overboard3d.updater.UpdateManager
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
}
