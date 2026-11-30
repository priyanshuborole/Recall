package com.zerotwodev.recall.domain

/** Whether the phone's own language model can be used. */
enum class ModelStatus { READY, NEEDS_DOWNLOAD, DOWNLOADING, UNAVAILABLE }

/**
 * The language model built into the phone (Gemini Nano on Android, Apple's Foundation Models on iOS).
 * Text sent here never leaves the phone.
 */
interface OnDeviceModel {
    suspend fun status(): ModelStatus

    /**
     * Starts the system's one-time model download if it isn't on the phone yet, and returns straight away.
     * The download can take minutes, so nobody should wait on it.
     */
    fun prepareInBackground()

    /** The model's reply, or null if it couldn't answer. */
    suspend fun generate(prompt: String): String?
}
