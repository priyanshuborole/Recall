package com.zerotwodev.recall

import com.zerotwodev.recall.domain.backupFileName
import com.zerotwodev.recall.domain.backupsToDelete
import com.zerotwodev.recall.domain.isBackupFileName
import com.zerotwodev.recall.util.sinceText
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupRulesTest {
    @Test
    fun keepsTheNewestSevenAndLeavesOtherFilesAlone() {
        val backups = (1..10).map { backupFileName("2026-12-${it + 20}") }
        val other = listOf("notes.txt", "recall-export-2026-12-01.zip")
        assertEquals(
            listOf(backupFileName("2026-12-23"), backupFileName("2026-12-22"), backupFileName("2026-12-21")),
            backupsToDelete((backups + other).shuffled()),
        )
        assertEquals(emptyList(), backupsToDelete(backups.take(7)))
    }

    @Test
    fun recognisesOnlyBackupNames() {
        assertTrue(isBackupFileName("recall-backup-2026-12-31.zip"))
        assertFalse(isBackupFileName("recall-backup-2026-12-31 (1).zip"))
        assertFalse(isBackupFileName("recall-export-2026-12-31.zip"))
    }

    @Test
    fun saysWhenTheLastBackupRan() {
        val zone = TimeZone.UTC
        val now = LocalDateTime(2026, 12, 31, 12, 0).toInstant(zone)
        assertEquals("today at 2:14 AM", LocalDateTime(2026, 12, 31, 2, 14).toInstant(zone).sinceText(now, zone))
        assertEquals("yesterday at 11:50 PM", LocalDateTime(2026, 12, 30, 23, 50).toInstant(zone).sinceText(now, zone))
        assertEquals("Mon, 28 Dec", LocalDateTime(2026, 12, 28, 9, 0).toInstant(zone).sinceText(now, zone))
    }
}
