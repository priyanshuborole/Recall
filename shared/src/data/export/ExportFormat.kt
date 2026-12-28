package com.zerotwodev.recall.data.export

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Bump when the shape of memories.json changes, and teach import to read the old shape. */
const val EXPORT_SCHEMA_VERSION = 1

/** memories.json at the root of an export zip. Media files sit beside it under media/. */
@Serializable
data class ExportBundle(
    val schemaVersion: Int = EXPORT_SCHEMA_VERSION,
    val app: String = "Recall",
    val exportedAt: String,
    val memories: List<ExportMemory>,
    /** Added with the Logs tab. Older exports have none, and older apps ignore it. */
    val habits: List<ExportHabit> = emptyList(),
)

@Serializable
data class ExportMemory(
    val id: String,
    val title: String,
    val body: String,
    val transcript: String? = null,
    val mood: String? = null,
    val type: String,
    /** ISO 8601, UTC. */
    val occurredAt: String,
    val isHidden: Boolean = false,
    val createdAt: String,
    val updatedAt: String,
    val place: ExportPlace? = null,
    val people: List<ExportPerson> = emptyList(),
    val reflections: List<ExportReflection> = emptyList(),
    val media: List<ExportMedia> = emptyList(),
    /** "What I learned". Absent in files from before it existed. */
    val lesson: String? = null,
)

@Serializable
data class ExportPlace(val id: String, val name: String)

@Serializable
data class ExportPerson(val id: String, val name: String)

@Serializable
data class ExportReflection(val id: String, val text: String, val createdAt: String)

@Serializable
data class ExportMedia(
    val id: String,
    /** "PHOTO" or "AUDIO". */
    val kind: String,
    /** Path inside the zip, such as "media/1f2e.jpg". */
    val path: String,
    val durationMs: Long? = null,
    val createdAt: String,
)

@Serializable
data class ExportHabit(
    val id: String,
    val name: String,
    /** CHECK, COUNT or MINUTES. */
    val kind: String,
    val goal: Int,
    /** MONDAY … SUNDAY. */
    val days: List<String>,
    val color: String,
    val paused: Boolean = false,
    val createdAt: String,
    val logs: List<ExportHabitLog> = emptyList(),
)

@Serializable
data class ExportHabitLog(
    /** yyyy-MM-dd. */
    val day: String,
    val amount: Int,
    val note: String? = null,
    val memoryId: String? = null,
)

val exportJson = Json {
    prettyPrint = true
    encodeDefaults = true
    ignoreUnknownKeys = true
}

fun ExportBundle.toJson(): String = exportJson.encodeToString(ExportBundle.serializer(), this)

fun exportBundleFromJson(text: String): ExportBundle = exportJson.decodeFromString(ExportBundle.serializer(), text)
