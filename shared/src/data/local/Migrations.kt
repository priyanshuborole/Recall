package com.zerotwodev.recall.data.local

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/** Version 2 adds the reflection table. The SQL matches schemas/<platform>/.../2.json exactly. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `reflection` (`id` TEXT NOT NULL, `memoryId` TEXT NOT NULL, " +
                "`text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "`deletedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_reflection_memoryId` ON `reflection` (`memoryId`)")
    }
}

/** Version 3 adds "What I learned" to memories. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `memory` ADD COLUMN `lesson` TEXT")
    }
}

/** Version 4 adds habits and their daily logs (the Logs tab). The SQL matches schemas/<platform>/.../4.json. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`goal` INTEGER NOT NULL, `daysMask` INTEGER NOT NULL, `color` TEXT NOT NULL, `pausedAt` INTEGER, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit_log` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, `day` TEXT NOT NULL, " +
                "`amount` INTEGER NOT NULL, `note` TEXT, `memoryId` TEXT, `createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_log_habitId_day` ON `habit_log` (`habitId`, `day`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_log_day` ON `habit_log` (`day`)")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
