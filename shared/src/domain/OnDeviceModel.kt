package com.zerotwodev.recall.domain

import kotlinx.coroutines.flow.StateFlow

/** Whether the phone's own language model can be used. */
enum class ModelStatus { READY, NEEDS_DOWNLOAD, DOWNLOADING, UNAVAILABLE }

/** The one-time model download, as Settings shows it. */
sealed interface ModelDownload {
    data object Idle : ModelDownload
    /** [fraction] is null until the phone says how big the download is. */
    data class Running(val fraction: Float?) : ModelDownload
    /** The phone holds big downloads until it's on Wi-Fi that isn't metered. */
    data object WaitingForWifi : ModelDownload
    data object Done : ModelDownload
    data object Failed : ModelDownload
}

/**
 * The language model built into the phone (Gemini Nano on Android, Apple's Foundation Models on iOS).
 * Text sent here never leaves the phone.
 */
interface OnDeviceModel {
    suspend fun status(): ModelStatus

    val download: StateFlow<ModelDownload>

    /** Starts the system's one-time model download, or picks up one that was cut short. Returns straight away. */
    fun startDownload()

    /** The model's reply, or null if it couldn't answer. */
    suspend fun generate(prompt: String): String?
}
