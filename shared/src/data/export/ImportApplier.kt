package com.zerotwodev.recall.data.export

import com.zerotwodev.recall.data.local.HabitEntity
import com.zerotwodev.recall.data.local.HabitLogEntity
import com.zerotwodev.recall.domain.ALL_DAYS
import com.zerotwodev.recall.domain.MAX_HABIT_NAME
import com.zerotwodev.recall.domain.daysToMask
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import com.zerotwodev.recall.data.local.AppDatabase
import com.zerotwodev.recall.data.local.MediaEntity
import com.zerotwodev.recall.data.local.MemoryEntity
import com.zerotwodev.recall.data.local.MemoryPersonEntity
import com.zerotwodev.recall.data.local.PersonEntity
import com.zerotwodev.recall.data.local.PlaceEntity
import com.zerotwodev.recall.data.local.ReflectionEntity
import com.zerotwodev.recall.data.monthDayOf
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

sealed interface VersionCheck {
    data object Ok : VersionCheck
    data object Newer : VersionCheck
    data object Invalid : VersionCheck
}

fun ExportBundle.versionCheck(): VersionCheck = when {
    app != "Recall" || schemaVersion < 1 -> VersionCheck.Invalid
    schemaVersion > EXPORT_SCHEMA_VERSION -> VersionCheck.Newer
    else -> VersionCheck.Ok
}

/** Only "media/<plain file name>" is accepted, so a zip can't write outside the media folder. */
fun safeMediaName(path: String): String? {
    val name = path.removePrefix("media/")
    if (name == path || name.isEmpty() || name.length > 128) return null
    return name.takeIf { n -> n.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' } && !n.startsWith(".") }
}

data class ImportPlan(val toImport: List<ExportMemory>, val alreadyHere: Int, val habits: List<ExportHabit> = emptyList()) {
    /** Media files these memories need, by plain file name. */
    val mediaFileNames: List<String> get() = toImport.flatMap { it.media }.mapNotNull { safeMediaName(it.path) }.distinct()
}

data class ImportResult(val restored: Int, val alreadyHere: Int)

/**
 * Adds what an export holds without duplicating anything. A memory that is already here is kept as it is;
 * one that was deleted here comes back. People and places are matched by id, then by name.
 */
class ImportApplier(private val database: AppDatabase, private val clock: Clock) {
    suspend fun plan(bundle: ExportBundle): ImportPlan {
        val dao = database.memoryDao()
        val (here, missing) = bundle.memories.partition { memory ->
            val existing = dao.getById(memory.id)
            existing != null && existing.deletedAt == null
        }
        return ImportPlan(missing, here.size, bundle.habits)
    }

    /** [availableFiles] are the media file names that were copied into the media folder. */
    suspend fun apply(plan: ImportPlan, availableFiles: Set<String>): ImportResult {
        val now = clock.now().toEpochMilliseconds()
        val zone = TimeZone.currentSystemDefault()
        database.useWriterConnection { connection ->
            connection.immediateTransaction {
                val people = mutableMapOf<String, String>()
                val places = mutableMapOf<String, String>()
                plan.toImport.forEach { m ->
                    val placeId = m.place?.let { p -> places.getOrPut(p.id) { placeIdFor(p, now) } }
                    val occurred = Instant.parse(m.occurredAt)
                    database.memoryDao().save(
                        MemoryEntity(
                            id = m.id,
                            title = m.title,
                            body = m.body,
                            transcript = m.transcript,
                            mood = m.mood,
                            type = m.type,
                            occurredAt = occurred.toEpochMilliseconds(),
                            monthDay = monthDayOf(occurred, zone),
                            placeId = placeId,
                            isHidden = m.isHidden,
                            createdAt = Instant.parse(m.createdAt).toEpochMilliseconds(),
                            updatedAt = now,
                            deletedAt = null,
                            lesson = m.lesson,
                        )
                    )
                    m.people.forEach { p ->
                        val personId = people.getOrPut(p.id) { personIdFor(p, now) }
                        database.memoryPersonDao().link(MemoryPersonEntity(m.id, personId))
                    }
                    m.reflections.forEach { r ->
                        val created = Instant.parse(r.createdAt).toEpochMilliseconds()
                        database.reflectionDao().insertIfMissing(ReflectionEntity(r.id, m.id, r.text, created, now, null))
                    }
                    m.media.forEach media@{ media ->
                        val name = safeMediaName(media.path) ?: return@media
                        if (name !in availableFiles) return@media
                        val created = Instant.parse(media.createdAt).toEpochMilliseconds()
                        database.mediaDao().saveIfMissing(
                            MediaEntity(media.id, m.id, media.kind, name, media.durationMs, created, now, null)
                        )
                    }
                }
                plan.habits.forEach { h -> importHabit(h, now) }
            }
        }
        return ImportResult(plan.toImport.size, plan.alreadyHere)
    }

    /** A habit that is already here keeps its own logs; only days it has no log for are added. */
    private suspend fun importHabit(h: ExportHabit, now: Long) {
        val created = runCatching { Instant.parse(h.createdAt).toEpochMilliseconds() }.getOrDefault(now)
        val days = h.days.mapNotNull { d -> DayOfWeek.entries.firstOrNull { it.name == d } }.toSet().ifEmpty { ALL_DAYS }
        database.habitDao().insertIfMissing(
            HabitEntity(
                id = h.id,
                name = h.name.take(MAX_HABIT_NAME),
                kind = h.kind,
                goal = h.goal.coerceIn(1, 1_000),
                daysMask = daysToMask(days),
                color = h.color,
                pausedAt = if (h.paused) now else null,
                createdAt = created,
                updatedAt = now,
                deletedAt = null,
            )
        )
        h.logs.forEach { log ->
            if (runCatching { LocalDate.parse(log.day) }.isFailure) return@forEach
            database.habitLogDao().insertIfMissing(
                HabitLogEntity(
                    id = Uuid.random().toString(),
                    habitId = h.id,
                    day = log.day,
                    amount = log.amount.coerceIn(0, 1_000),
                    note = log.note,
                    memoryId = log.memoryId,
                    createdAt = now,
                    updatedAt = now,
                    deletedAt = null,
                )
            )
        }
    }

    private suspend fun personIdFor(p: ExportPerson, now: Long): String {
        val dao = database.personDao()
        val existing = dao.getById(p.id)
        if (existing != null && existing.deletedAt == null) return existing.id
        dao.findByName(p.name)?.let { return it.id }
        // The same id was deleted here, so this person comes back under a new id.
        val id = if (existing == null) p.id else Uuid.random().toString()
        dao.insert(PersonEntity(id, p.name, now, now, null))
        return id
    }

    private suspend fun placeIdFor(p: ExportPlace, now: Long): String {
        val dao = database.placeDao()
        val existing = dao.getById(p.id)
        if (existing != null && existing.deletedAt == null) return existing.id
        dao.findByName(p.name)?.let { return it.id }
        val id = if (existing == null) p.id else Uuid.random().toString()
        dao.insert(PlaceEntity(id, p.name, null, null, now, now, null))
        return id
    }
}
