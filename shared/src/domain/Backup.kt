package com.zerotwodev.recall.domain

import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Instant

/** How many nightly backups are kept in the folder. Older ones are deleted. */
const val BACKUPS_KEPT = 7

data class BackupStatus(
    val enabled: Boolean = false,
    /** The chosen folder's name as the phone shows it, such as "Recall backups". */
    val folderName: String? = null,
    val lastBackupAt: Instant? = null,
    /** True when the most recent attempt failed, for example because the folder is gone. */
    val lastFailed: Boolean = false,
    val running: Boolean = false,
)

/** A backup zip saved to a folder the person picked, once a day while the phone charges. */
interface AutoBackup {
    val status: StateFlow<BackupStatus>

    /** Shows the folder picker. Picking one turns the nightly backup on. Returns false if cancelled. */
    suspend fun chooseFolder(): Boolean

    fun turnOff()

    /** Saves a backup now. Returns whether it worked. */
    suspend fun backUpNow(): Boolean

    /** Reads the status again, since the nightly job may have run while the app was closed. */
    fun refresh()
}

/** "recall-backup-2026-12-31.zip" */
fun backupFileName(day: String): String = "recall-backup-$day.zip"

fun isBackupFileName(name: String): Boolean = Regex("""recall-backup-\d{4}-\d{2}-\d{2}\.zip""").matches(name)

/** The backups to delete so only the newest [keep] stay. Names sort by date. */
fun backupsToDelete(names: List<String>, keep: Int = BACKUPS_KEPT): List<String> =
    names.filter(::isBackupFileName).sortedDescending().drop(keep)
