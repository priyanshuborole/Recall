package com.zerotwodev.recall.data.local

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReflectionDao {
    @Insert
    suspend fun insert(reflection: ReflectionEntity)

    /** For import: a reflection that is already here is left as it is. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(reflection: ReflectionEntity)

    @Query("SELECT * FROM reflection WHERE memoryId = :memoryId AND deletedAt IS NULL ORDER BY createdAt")
    fun observeFor(memoryId: String): Flow<List<ReflectionEntity>>

    @Query("SELECT * FROM reflection WHERE deletedAt IS NULL ORDER BY createdAt")
    suspend fun allActive(): List<ReflectionEntity>

    @Query("UPDATE reflection SET deletedAt = :now, updatedAt = :now WHERE id = :id")
    suspend fun softDelete(id: String, now: Long)
}
