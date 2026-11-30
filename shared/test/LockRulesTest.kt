package com.zerotwodev.recall

import com.zerotwodev.recall.domain.LockAfter
import com.zerotwodev.recall.domain.shouldLockOnReturn
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LockRulesTest {
    @Test
    fun phoneLockOptionIgnoresTimeAway() =
        assertFalse(shouldLockOnReturn(LockAfter.PHONE_LOCK, awayMs = 3_600_000, screenOffWhileAway = false, returningFromOwnScreen = false))

    @Test
    fun screenTurningOffAlwaysLocks() =
        assertTrue(shouldLockOnReturn(LockAfter.FIVE_MINUTES, awayMs = 1_000, screenOffWhileAway = true, returningFromOwnScreen = true))

    @Test
    fun timedOptionsLockOnlyAfterTheirTime() {
        assertFalse(shouldLockOnReturn(LockAfter.ONE_MINUTE, awayMs = 59_000, screenOffWhileAway = false, returningFromOwnScreen = false))
        assertTrue(shouldLockOnReturn(LockAfter.ONE_MINUTE, awayMs = 60_000, screenOffWhileAway = false, returningFromOwnScreen = false))
        assertTrue(shouldLockOnReturn(LockAfter.IMMEDIATELY, awayMs = 1, screenOffWhileAway = false, returningFromOwnScreen = false))
    }

    @Test
    fun ownPickerDoesNotLockEvenWhenImmediate() =
        assertFalse(shouldLockOnReturn(LockAfter.IMMEDIATELY, awayMs = 20_000, screenOffWhileAway = false, returningFromOwnScreen = true))
}
