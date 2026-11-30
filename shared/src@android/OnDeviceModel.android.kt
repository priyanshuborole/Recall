package com.zerotwodev.recall

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.zerotwodev.recall.domain.ModelStatus
import com.zerotwodev.recall.domain.OnDeviceModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/** Gemini Nano through ML Kit's Prompt API. Runs in Android's AICore; nothing goes to a server. */
class AndroidOnDeviceModel : OnDeviceModel {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var download: Job? = null

    private val model: GenerativeModel? by lazy {
        try {
            Generation.getClient()
        } catch (e: Throwable) {
            Log.w(TAG, "Prompt API not available", e)
            null
        }
    }

    override suspend fun status(): ModelStatus {
        val client = model ?: return ModelStatus.UNAVAILABLE
        return try {
            when (val status = client.checkStatus()) {
                FeatureStatus.AVAILABLE -> ModelStatus.READY
                FeatureStatus.DOWNLOADABLE -> ModelStatus.NEEDS_DOWNLOAD
                FeatureStatus.DOWNLOADING -> ModelStatus.DOWNLOADING
                else -> ModelStatus.UNAVAILABLE.also { Log.i(TAG, "Model status $status") }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't check the model", e)
            ModelStatus.UNAVAILABLE
        }
    }

    override fun prepareInBackground() {
        if (download?.isActive == true) return
        val client = model ?: return
        download = scope.launch {
            if (status() != ModelStatus.NEEDS_DOWNLOAD) return@launch
            try {
                val end = client.download().first { it is DownloadStatus.DownloadCompleted || it is DownloadStatus.DownloadFailed }
                Log.i(TAG, "Model download ended: $end")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Model download failed", e)
            }
        }
    }

    override suspend fun generate(prompt: String): String? {
        val client = model ?: return null
        return try {
            val request = generateContentRequest(TextPart(prompt)) {
                temperature = 0.2f
                topK = 10
                maxOutputTokens = 700
            }
            client.generateContent(request).candidates.firstOrNull()?.text
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Model couldn't answer", e)
            null
        }
    }

    private companion object {
        const val TAG = "RecallModel"
    }
}
