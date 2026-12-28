package com.zerotwodev.recall.data.local

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Insert
    suspend fun insert(habit: HabitEntity)

    /** For import: a habit that is already here is left as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(habit: HabitEntity)

    @Query("SELECT * FROM habit WHERE deletedAt IS NULL ORDER BY createdAt")
    suspend fun allActive(): List<HabitEntity>

    @Query("SELECT * FROM habit WHERE deletedAt IS NULL ORDER BY createdAt")
    fun observeAll(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habit WHERE id = :id AND deletedAt IS NULL")
    fun observeById(id: String): Flow<HabitEntity?>

    @Query("SELECT * FROM habit WHERE id = :id")
    suspend fun byId(id: String): HabitEntity?

    @Query(
        "UPDATE habit SET name = :name, kind = :kind, goal = :goal, daysMask = :daysMask, color = :color, " +
            "updatedAt = :now WHERE id = :id"
    )
    suspend fun update(id: String, name: String, kind: String, goal: Int, daysMask: Int, color: String, now: Long)

    @Query("UPDATE habit SET pausedAt = :pausedAt, updatedAt = :now WHERE id = :id")
    suspend fun setPausedAt(id: String, pausedAt: Long?, now: Long)

    @Query("UPDATE habit SET deletedAt = :now, updatedAt = :now WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)
}

@Dao
interface HabitLogDao {
    @Upsert
    suspend fun upsert(log: HabitLogEntity)

    /** For import: a log that is already here is left as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(log: HabitLogEntity)

    @Query("SELECT * FROM habit_log WHERE deletedAt IS NULL ORDER BY day")
    suspend fun allActive(): List<HabitLogEntity>

    @Query("SELECT * FROM habit_log WHERE habitId = :habitId AND day = :day")
    suspend fun find(habitId: String, day: String): HabitLogEntity?

    // "yyyy-MM-dd" strings sort the same way as the dates, so BETWEEN works.
    @Query(
        "SELECT habit_log.* FROM habit_log JOIN habit ON habit.id = habit_log.habitId " +
            "WHERE habit_log.day BETWEEN :from AND :to AND habit_log.deletedAt IS NULL AND habit.deletedAt IS NULL"
    )
    fun observeBetween(from: String, to: String): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_log WHERE habitId = :habitId AND day BETWEEN :from AND :to AND deletedAt IS NULL ORDER BY day DESC")
    fun observeFor(habitId: String, from: String, to: String): Flow<List<HabitLogEntity>>
}
