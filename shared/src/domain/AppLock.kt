package com.zerotwodev.recall.domain

/** Locks the app behind the phone's own fingerprint, face or PIN. Recall never stores a PIN of its own. */
interface AppLock {
    /** False when the phone has no screen lock, so there is nothing to unlock with. */
    fun canLock(): Boolean

    /** Shows the system prompt. Returns true once the person is confirmed. */
    suspend fun unlock(): Boolean

    /** When the phone's screen last turned off, in epoch milliseconds, or null if not since the app started. */
    fun lastScreenOffAt(): Long?
}

/**
 * Whether to lock when Recall comes back to the front.
 * The phone locking always counts. Recall's own picker and permission screens don't count as leaving.
 */
fun shouldLockOnReturn(lockAfter: LockAfter, awayMs: Long, screenOffWhileAway: Boolean, returningFromOwnScreen: Boolean): Boolean =
    when {
        screenOffWhileAway -> true
        returningFromOwnScreen -> false
        else -> lockAfter.awayMs?.let { awayMs >= it } ?: false
    }
