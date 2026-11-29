package com.zerotwodev.recall

import com.zerotwodev.recall.data.export.EXPORT_SCHEMA_VERSION
import com.zerotwodev.recall.data.export.ExportBundle
import com.zerotwodev.recall.data.export.VersionCheck
import com.zerotwodev.recall.data.export.safeMediaName
import com.zerotwodev.recall.data.export.versionCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImportRulesTest {
    private fun bundle(version: Int, app: String = "Recall") =
        ExportBundle(schemaVersion = version, app = app, exportedAt = "2026-11-29T10:00:00Z", memories = emptyList())

    @Test
    fun acceptsCurrentVersion() = assertEquals(VersionCheck.Ok, bundle(EXPORT_SCHEMA_VERSION).versionCheck())

    @Test
    fun refusesNewerVersion() = assertEquals(VersionCheck.Newer, bundle(EXPORT_SCHEMA_VERSION + 1).versionCheck())

    @Test
    fun refusesOtherApps() = assertEquals(VersionCheck.Invalid, bundle(1, app = "Other").versionCheck())

    @Test
    fun acceptsPlainMediaNames() = assertEquals("a1-b2_c.jpg", safeMediaName("media/a1-b2_c.jpg"))

    @Test
    fun refusesPathsThatEscapeTheMediaFolder() {
        assertNull(safeMediaName("media/../databases/recall.db"))
        assertNull(safeMediaName("media/sub/a.jpg"))
        assertNull(safeMediaName("../a.jpg"))
        assertNull(safeMediaName("media/.hidden"))
        assertNull(safeMediaName("media/"))
    }
}
