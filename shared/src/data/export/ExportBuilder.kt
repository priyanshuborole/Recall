package com.zerotwodev.recall.data.export

import com.zerotwodev.recall.domain.maskToDays
import com.zerotwodev.recall.data.local.AppDatabase
import kotlin.time.Clock
import kotlin.time.Instant

/** Everything an export zip holds: the JSON and the media files it points to. */
class ExportContent(val bundle: ExportBundle, val mediaFileNames: List<String>)

/** Reads every memory that hasn't been deleted, with its people, place, reflections and media. */
class ExportBuilder(private val database: AppDatabase, private val clock: Clock) {
    suspend fun build(): ExportContent {
        val memories = database.memoryDao().allActive()
        val media = database.mediaDao().allActive().groupBy { it.memoryId }
        val people = database.memoryPersonDao().allLinks().groupBy { it.memoryId }
        val places = database.placeDao().allActive().associateBy { it.id }
        val reflections = database.reflectionDao().allActive().groupBy { it.memoryId }

        val exported = memories.map { m ->
            ExportMemory(
                id = m.id,
                title = m.title,
                body = m.body,
                transcript = m.transcript,
                mood = m.mood,
                type = m.type,
                occurredAt = iso(m.occurredAt),
                isHidden = m.isHidden,
                lesson = m.lesson,
                createdAt = iso(m.createdAt),
                updatedAt = iso(m.updatedAt),
                place = m.placeId?.let { places[it] }?.let { ExportPlace(it.id, it.name) },
                people = people[m.id].orEmpty().map { ExportPerson(it.personId, it.name) },
                reflections = reflections[m.id].orEmpty().map { ExportReflection(it.id, it.text, iso(it.createdAt)) },
                media = media[m.id].orEmpty().map {
                    ExportMedia(it.id, it.kind, "media/${it.fileName}", it.durationMs, iso(it.createdAt))
                },
            )
        }
        val logs = database.habitLogDao().allActive().groupBy { it.habitId }
        val habits = database.habitDao().allActive().map { h ->
            ExportHabit(
                id = h.id,
                name = h.name,
                kind = h.kind,
                goal = h.goal,
                days = maskToDays(h.daysMask).sortedBy { it.ordinal }.map { it.name },
                color = h.color,
                paused = h.pausedAt != null,
                createdAt = iso(h.createdAt),
                logs = logs[h.id].orEmpty().map { ExportHabitLog(it.day, it.amount, it.note, it.memoryId) },
            )
        }
        val files = exported.flatMap { it.media }.map { it.path.removePrefix("media/") }
        return ExportContent(ExportBundle(exportedAt = clock.now().toString(), memories = exported, habits = habits), files)
    }

    private fun iso(millis: Long): String = Instant.fromEpochMilliseconds(millis).toString()
}
