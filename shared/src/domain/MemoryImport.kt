package com.zerotwodev.recall.domain

sealed interface ImportOutcome {
    data class Restored(val restored: Int, val alreadyHere: Int, val missingFiles: Int) : ImportOutcome
    data object NewerVersion : ImportOutcome
    data object NotAnExport : ImportOutcome
    data object Cancelled : ImportOutcome
    data object Failed : ImportOutcome
}

/** Reads a zip made by export and adds what isn't already here. */
interface MemoryImport {
    suspend fun import(): ImportOutcome
}
