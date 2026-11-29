package com.zerotwodev.recall.domain

sealed interface ExportOutcome {
    data class Saved(val memoryCount: Int, val missingFiles: Int) : ExportOutcome
    data object Cancelled : ExportOutcome
    data object Failed : ExportOutcome
}

/** Writes a zip of memories.json plus media to a place the person chooses. */
interface MemoryExport {
    suspend fun export(): ExportOutcome
}
