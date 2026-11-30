package com.zerotwodev.recall.domain

/** Whether the phone's own language model can be used. */
enum class ModelStatus { READY, NEEDS_DOWNLOAD, DOWNLOADING, UNAVAILABLE }

/**
 * The language model built into the phone (Gemini Nano on Android, Apple's Foundation Models on iOS).
 * Text sent here never leaves the phone.
 */
interface OnDeviceModel {
    suspend fun status(): ModelStatus

    /** Downloads the model through the system if it isn't on the phone yet. Returns true once it's ready. */
    suspend fun prepare(): Boolean

    /** The model's reply, or null if it couldn't answer. */
    suspend fun generate(prompt: String): String?
}
