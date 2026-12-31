package com.zerotwodev.recall

import android.content.Context
import android.net.Uri
import com.zerotwodev.recall.data.export.ExportBuilder
import com.zerotwodev.recall.data.export.ExportContent
import com.zerotwodev.recall.data.export.toJson
import com.zerotwodev.recall.domain.ExportOutcome
import com.zerotwodev.recall.domain.MemoryExport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Uses Android's "Save to" screen, so the zip can go to Downloads, Drive or anywhere the person picks. */
class AndroidMemoryExport(private val context: Context, private val builder: ExportBuilder) : MemoryExport {
    /** Opens the system save screen with a suggested file name. */
    var launcher: ((suggestedName: String) -> Unit)? = null
    private var pending: CompletableDeferred<Uri?>? = null
    private val mediaDir = File(context.filesDir, "media")

    override suspend fun export(): ExportOutcome {
        val launch = launcher ?: return ExportOutcome.Failed
        val content = try {
            builder.build()
        } catch (_: Exception) {
            return ExportOutcome.Failed
        }
        val result = CompletableDeferred<Uri?>()
        pending = result
        launch("recall-export-${content.bundle.exportedAt.take(10)}.zip")
        val uri = result.await() ?: return ExportOutcome.Cancelled
        return withContext(Dispatchers.IO) {
            try {
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext ExportOutcome.Failed
                val missing = writeExportZip(content, mediaDir, out)
                ExportOutcome.Saved(content.bundle.memories.size, missing)
            } catch (_: Exception) {
                ExportOutcome.Failed
            }
        }
    }

    fun onResult(uri: Uri?) {
        pending?.complete(uri)
        pending = null
    }
}

/** Writes memories.json and the photos into a zip, then closes [out]. Returns how many photos were missing. */
internal fun writeExportZip(content: ExportContent, mediaDir: File, out: OutputStream): Int {
    var missing = 0
    ZipOutputStream(out.buffered()).use { zip ->
        zip.putNextEntry(ZipEntry("memories.json"))
        zip.write(content.bundle.toJson().encodeToByteArray())
        zip.closeEntry()
        content.mediaFileNames.distinct().forEach { name ->
            val file = File(mediaDir, File(name).name)
            if (!file.isFile) {
                missing++
                return@forEach
            }
            zip.putNextEntry(ZipEntry("media/${file.name}"))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
    return missing
}
