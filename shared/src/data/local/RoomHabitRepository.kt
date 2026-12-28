package com.zerotwodev.recall.data.local

import com.zerotwodev.recall.domain.Habit
import com.zerotwodev.recall.domain.HabitColor
import com.zerotwodev.recall.domain.HabitDraft
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.HabitLog
import com.zerotwodev.recall.domain.HabitRepository
import com.zerotwodev.recall.domain.MAX_HABIT_NAME
import com.zerotwodev.recall.domain.MemoryDraft
import com.zerotwodev.recall.domain.MemoryRepository
import com.zerotwodev.recall.domain.MemoryType
import com.zerotwodev.recall.domain.amountText
import com.zerotwodev.recall.domain.daysToMask
import com.zerotwodev.recall.domain.maskToDays
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.uuid.Uuid

class RoomHabitRepository(
    database: AppDatabase,
    private val memories: MemoryRepository,
    private val clock: Clock,
) : HabitRepository {

    private val habits = database.habitDao()
    private val logs = database.habitLogDao()
    private val timeZone: TimeZone get() = TimeZone.currentSystemDefault()

    override fun observeHabits(): Flow<List<Habit>> = habits.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeHabit(id: String): Flow<Habit?> = habits.observeById(id).map { it?.toDomain() }

    override fun observeLogs(from: LocalDate, to: LocalDate): Flow<List<HabitLog>> =
        logs.observeBetween(from.toString(), to.toString()).map { rows -> rows.map { it.toDomain() } }

    override fun observeLogsFor(habitId: String, from: LocalDate, to: LocalDate): Flow<List<HabitLog>> =
        logs.observeFor(habitId, from.toString(), to.toString()).map { rows -> rows.map { it.toDomain() } }

    override suspend fun create(draft: HabitDraft): String {
        val now = now()
        val clean = draft.cleaned()
        val habit = HabitEntity(
            id = Uuid.random().toString(),
            name = clean.name,
            kind = clean.kind.name,
            goal = clean.goal,
            daysMask = daysToMask(clean.days),
            color = clean.color.name,
            pausedAt = null,
            createdAt = now,
            updatedAt = now,
            deletedAt = null,
        )
        habits.insert(habit)
        return habit.id
    }

    override suspend fun update(id: String, draft: HabitDraft) {
        val clean = draft.cleaned()
        habits.update(id, clean.name, clean.kind.name, clean.goal, daysToMask(clean.days), clean.color.name, now())
    }

    override suspend fun setPaused(id: String, paused: Boolean) {
        val now = now()
        habits.setPausedAt(id, if (paused) now else null, now)
    }

    override suspend fun delete(id: String) = habits.softDelete(id, now())

    override suspend fun setAmount(habitId: String, day: LocalDate, amount: Int) {
        val existing = logs.find(habitId, day.toString())
        write(habitId, day, amount.coerceAtLeast(0), existing?.note, existing?.memoryId, existing)
    }

    override suspend fun saveLog(habitId: String, day: LocalDate, amount: Int, note: String?, keepAsMemory: Boolean) {
        val existing = logs.find(habitId, day.toString())
        val cleanNote = note?.trim()?.ifEmpty { null }
        var memoryId = existing?.memoryId
        val habit = habits.byId(habitId)?.toDomain()
        if (keepAsMemory && cleanNote != null && habit != null) {
            val title = "${habit.name} · ${habit.amountText(amount)}"
            val id = memoryId
            if (id != null && memories.observeDetails(id).firstOrNull() != null) {
                memories.setBody(id, cleanNote)
                memories.setTitle(id, title)
            } else {
                memoryId = memories.create(
                    MemoryDraft(body = cleanNote, type = MemoryType.TEXT, title = title, occurredAt = occurredAt(day)),
                )
            }
        }
        write(habitId, day, amount.coerceAtLeast(0), cleanNote, memoryId, existing)
    }

    /** Today's logs happen now; a log for an earlier day is placed in that day's evening. */
    private fun occurredAt(day: LocalDate) =
        if (day == clock.now().toLocalDateTime(timeZone).date) clock.now() else day.atTime(LocalTime(20, 0)).toInstant(timeZone)

    private suspend fun write(habitId: String, day: LocalDate, amount: Int, note: String?, memoryId: String?, existing: HabitLogEntity?) {
        val now = now()
        logs.upsert(
            HabitLogEntity(
                id = existing?.id ?: Uuid.random().toString(),
                habitId = habitId,
                day = day.toString(),
                amount = amount,
                note = note,
                memoryId = memoryId,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                deletedAt = null,
            ),
        )
    }

    private fun now() = clock.now().toEpochMilliseconds()
}

internal fun HabitDraft.cleaned(): HabitDraft = copy(
    name = name.trim().take(MAX_HABIT_NAME),
    goal = if (kind == HabitKind.CHECK) 1 else goal.coerceIn(1, 1_000),
)

internal fun HabitEntity.toDomain() = Habit(
    id = id,
    name = name,
    kind = HabitKind.entries.firstOrNull { it.name == kind } ?: HabitKind.CHECK,
    goal = goal,
    days = maskToDays(daysMask),
    color = HabitColor.entries.firstOrNull { it.name == color } ?: HabitColor.CLAY,
    paused = pausedAt != null,
)

internal fun HabitLogEntity.toDomain() = HabitLog(
    habitId = habitId,
    day = LocalDate.parse(day),
    amount = amount,
    note = note,
    memoryId = memoryId,
)
