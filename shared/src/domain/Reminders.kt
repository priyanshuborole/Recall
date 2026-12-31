package com.zerotwodev.recall.domain

/** Schedules the nightly question. Scheduling again replaces the previous time. */
interface ReminderScheduler {
    fun schedule(minuteOfDay: Int)
    fun cancel()

    /** False when the phone only allows an inexact time, which can be up to an hour late. */
    fun isOnTime(): Boolean = true

    /** Opens the phone's setting that lets the question arrive on time. */
    fun openOnTimeSettings() {}
}

interface NotificationPermission {
    fun isGranted(): Boolean

    /** Shows the system prompt if needed and returns whether notifications are allowed. */
    suspend fun request(): Boolean

    /** Opens the phone's notification settings for Recall, for when the prompt can no longer be shown. */
    fun openSettings() {}
}
