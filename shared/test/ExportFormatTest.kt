package com.zerotwodev.recall

import com.zerotwodev.recall.data.export.EXPORT_SCHEMA_VERSION
import com.zerotwodev.recall.data.export.ExportBundle
import com.zerotwodev.recall.data.export.ExportMedia
import com.zerotwodev.recall.data.export.ExportMemory
import com.zerotwodev.recall.data.export.ExportPerson
import com.zerotwodev.recall.data.export.exportBundleFromJson
import com.zerotwodev.recall.data.export.toJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExportFormatTest {
    private val bundle = ExportBundle(
        exportedAt = "2026-11-29T10:00:00Z",
        memories = listOf(
            ExportMemory(
                id = "m1",
                title = "Amma’s \"birthday\" dinner",
                body = "Line one\nLine two",
                type = "VOICE",
                occurredAt = "2026-10-25T15:10:00Z",
                createdAt = "2026-10-25T15:10:00Z",
                updatedAt = "2026-10-25T15:12:00Z",
                people = listOf(ExportPerson("p1", "Amma")),
                media = listOf(ExportMedia("x1", "PHOTO", "media/a.jpg", createdAt = "2026-10-25T15:10:00Z")),
            )
        ),
    )

    @Test
    fun includesSchemaVersion() = assertTrue(bundle.toJson().contains("\"schemaVersion\": $EXPORT_SCHEMA_VERSION"))

    @Test
    fun roundTripsQuotesNewlinesAndUnicode() = assertEquals(bundle, exportBundleFromJson(bundle.toJson()))

    @Test
    fun ignoresFieldsAddedByNewerVersions() {
        val newer = bundle.toJson().replaceFirst("\"app\"", "\"futureField\": 1, \"app\"")
        assertEquals(bundle, exportBundleFromJson(newer))
    }

    @Test
    fun habitsRoundTripAndOldExportsHaveNone() {
        val withHabits = bundle.copy(
            habits = listOf(
                com.zerotwodev.recall.data.export.ExportHabit(
                    id = "h1", name = "Walk", kind = "MINUTES", goal = 30, days = listOf("MONDAY", "FRIDAY"),
                    color = "MOSS", createdAt = "2026-12-01T08:00:00Z",
                    logs = listOf(com.zerotwodev.recall.data.export.ExportHabitLog("2026-12-28", 35, "By the lake", "m1")),
                ),
            ),
        )
        assertEquals(withHabits, exportBundleFromJson(withHabits.toJson()))
        val old = bundle.toJson().replace(Regex(",\\s*\"habits\": \\[\\s*]"), "")
        assertTrue("habits" !in old)
        assertEquals(emptyList(), exportBundleFromJson(old).habits)
    }
}
