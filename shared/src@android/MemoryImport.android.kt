package com.zerotwodev.recall

import android.content.Context
import android.net.Uri
import com.zerotwodev.recall.data.export.ImportApplier
import com.zerotwodev.recall.data.export.VersionCheck
import com.zerotwodev.recall.data.export.exportBundleFromJson
import com.zerotwodev.recall.data.export.safeMediaName
import com.zerotwodev.recall.data.export.versionCheck
import com.zerotwodev.recall.domain.ImportOutcome
import com.zerotwodev.recall.domain.MemoryImport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import kotlin.uuid.Uuid

private const val MAX_JSON_BYTES = 50L * 1024 * 1024

class AndroidMemoryImport(private val context: Context, private val applier: ImportApplier) : MemoryImport {
    /** Opens the system file picker for a zip. */
    var launcher: (() -> Unit)? = null
    private var pending: CompletableDeferred<Uri?>? = null
    private val mediaDir = File(context.filesDir, "media")

    override suspend fun import(): ImportOutcome {
        val launch = launcher ?: return ImportOutcome.Failed
        val result = CompletableDeferred<Uri?>()
        pending = result
        launch()
        val uri = result.await() ?: return ImportOutcome.Cancelled
        val work = File(context.cacheDir, "import-${Uuid.random()}")
        return try {
            withContext(Dispatchers.IO) { importFrom(uri, work) }
        } catch (_: Exception) {
            ImportOutcome.Failed
        } finally {
            withContext(Dispatchers.IO) { work.deleteRecursively() }
        }
    }

    private suspend fun importFrom(uri: Uri, work: File): ImportOutcome {
        work.mkdirs()
        var json: String? = null
        // Read every entry once. Only memories.json and media/<plain name> are kept; anything else is skipped.
        // Android refuses zips with unsafe entry paths by throwing ZipException; that is not an export.
        try {
            readZip(uri, work) { json = it } ?: return ImportOutcome.Failed
        } catch (_: ZipException) {
            return ImportOutcome.NotAnExport
        }
        return importBundle(json, work)
    }

    /** Returns null if the file could not be opened. Throws ZipException for unsafe or oversized entries. */
    private fun readZip(uri: Uri, work: File, onJson: (String) -> Unit): Unit? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when {
                        entry.isDirectory -> Unit
                        entry.name == "memories.json" -> {
                            val bytes = zip.readBytes()
                            if (bytes.size > MAX_JSON_BYTES) throw ZipException("memories.json is too large")
                            onJson(bytes.decodeToString())
                        }
                        else -> safeMediaName(entry.name)?.let { name ->
                            File(work, name).outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
            }
        }

    private suspend fun importBundle(json: String?, work: File): ImportOutcome {
        val bundle = try {
            exportBundleFromJson(json ?: return ImportOutcome.NotAnExport)
        } catch (_: Exception) {
            return ImportOutcome.NotAnExport
        }
        when (bundle.versionCheck()) {
            VersionCheck.Newer -> return ImportOutcome.NewerVersion
            VersionCheck.Invalid -> return ImportOutcome.NotAnExport
            VersionCheck.Ok -> Unit
        }

        val plan = applier.plan(bundle)
        mediaDir.mkdirs()
        val copied = mutableListOf<File>()
        val available = mutableSetOf<String>()
        var missing = 0
        plan.mediaFileNames.forEach { name ->
            val source = File(work, name)
            val target = File(mediaDir, name)
            when {
                target.exists() -> available += name
                source.isFile && source.copyTo(target).exists() -> {
                    copied += target
                    available += name
                }
                else -> missing++
            }
        }
        return try {
            val applied = applier.apply(plan, available)
            ImportOutcome.Restored(applied.restored, applied.alreadyHere, missing)
        } catch (e: Exception) {
            copied.forEach { it.delete() }
            throw e
        }
    }

    fun onResult(uri: Uri?) {
        pending?.complete(uri)
        pending = null
    }
}
