package com.zerotwodev.recall

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.zerotwodev.recall.data.export.ExportBuilder
import com.zerotwodev.recall.domain.AutoBackup
import com.zerotwodev.recall.domain.BackupStatus
import com.zerotwodev.recall.domain.backupFileName
import com.zerotwodev.recall.domain.backupsToDelete
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Instant

private const val PREFS = "recall_backup"
private const val KEY_FOLDER = "folder_uri"
private const val KEY_FOLDER_NAME = "folder_name"
private const val KEY_LAST_AT = "last_backup_at"
private const val KEY_LAST_FAILED = "last_failed"
private const val JOB_ID = 4201

/**
 * Saves the export zip into a folder picked with Android's folder picker, which also offers Google Drive.
 * A daily job runs it while the phone is charging, and keeps the newest seven backups.
 */
class AndroidAutoBackup(
    private val context: Context,
    private val builder: ExportBuilder,
    private val clock: Clock = Clock.System,
) : AutoBackup {
    /** Opens the system folder picker. The activity connects this. */
    var launcher: (() -> Unit)? = null
    private var pending: CompletableDeferred<Uri?>? = null
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val mediaDir = File(context.filesDir, "media")
    private val lock = Mutex()
    private val _status = MutableStateFlow(read())
    override val status: StateFlow<BackupStatus> = _status.asStateFlow()

    override suspend fun chooseFolder(): Boolean {
        val launch = launcher ?: return false
        val result = CompletableDeferred<Uri?>()
        pending = result
        launch()
        val tree = result.await() ?: return false
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(tree, flags) }.onFailure { return false }
        folderUri()?.takeIf { it != tree }?.let { old ->
            runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) }
        }
        prefs.edit()
            .putString(KEY_FOLDER, tree.toString())
            .putString(KEY_FOLDER_NAME, withContext(Dispatchers.IO) { folderName(tree) })
            .putBoolean(KEY_LAST_FAILED, false)
            .apply()
        scheduleDailyBackup(context)
        refresh()
        return true
    }

    fun onFolderPicked(uri: Uri?) {
        pending?.complete(uri)
        pending = null
    }

    override fun turnOff() {
        folderUri()?.let { old ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    old, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        prefs.edit().remove(KEY_FOLDER).remove(KEY_FOLDER_NAME).apply()
        context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
        refresh()
    }

    override suspend fun backUpNow(): Boolean = lock.withLock {
        val tree = folderUri() ?: return false
        _status.update { it.copy(running = true) }
        val ok = withContext(Dispatchers.IO) { runCatching { writeBackup(tree) }.isSuccess }
        prefs.edit().apply {
            putBoolean(KEY_LAST_FAILED, !ok)
            if (ok) putLong(KEY_LAST_AT, clock.now().toEpochMilliseconds())
        }.commit()
        _status.value = read()
        ok
    }

    override fun refresh() {
        _status.update { read().copy(running = it.running) }
    }

    private suspend fun writeBackup(tree: Uri) {
        val resolver = context.contentResolver
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val content = builder.build()
        val day = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
        val name = backupFileName(day)
        val existing = children(tree)
        // A second backup on the same day replaces the first.
        existing[name]?.let { DocumentsContract.deleteDocument(resolver, it) }
        val file = DocumentsContract.createDocument(resolver, folder, "application/zip", name)
            ?: error("Couldn't create the backup file")
        try {
            val out = resolver.openOutputStream(file, "wt") ?: error("Couldn't open the backup file")
            writeExportZip(content, mediaDir, out)
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, file) }
            throw e
        }
        val now = children(tree)
        backupsToDelete(now.keys.toList()).forEach { old ->
            now[old]?.let { runCatching { DocumentsContract.deleteDocument(context.contentResolver, it) } }
        }
    }

    /** The folder's files by name. */
    private fun children(tree: Uri): Map<String, Uri> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val found = mutableMapOf<String, Uri>()
        context.contentResolver.query(childrenUri, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                found[name] = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            }
        }
        return found
    }

    private fun folderUri(): Uri? = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse)

    private fun folderName(tree: Uri): String? = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    private fun read(): BackupStatus {
        val tree = folderUri()
        return BackupStatus(
            enabled = tree != null,
            folderName = tree?.let { prefs.getString(KEY_FOLDER_NAME, null) },
            lastBackupAt = prefs.getLong(KEY_LAST_AT, 0L).takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds),
            lastFailed = tree != null && prefs.getBoolean(KEY_LAST_FAILED, false),
        )
    }
}

/** Once a day while charging. Android picks the moment, which is usually overnight. */
internal fun scheduleDailyBackup(context: Context) {
    val job = JobInfo.Builder(JOB_ID, ComponentName(context, BackupJobService::class.java))
        .setPeriodic(TimeUnit.DAYS.toMillis(1), TimeUnit.HOURS.toMillis(6))
        .setRequiresCharging(true)
        .setRequiresBatteryNotLow(true)
        .setPersisted(true)
        .build()
    context.getSystemService(JobScheduler::class.java).schedule(job)
}

class BackupJobService : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val backup = (applicationContext as? HasAppContainer)?.container?.autoBackup ?: return false
        work = CoroutineScope(Dispatchers.IO).launch {
            // No retry on failure: a missing folder won't fix itself, so the next daily run is enough.
            backup.backUpNow()
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }
}
