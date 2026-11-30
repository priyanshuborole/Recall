package com.zerotwodev.recall

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.zerotwodev.recall.domain.ModelDownload
import com.zerotwodev.recall.domain.ModelStatus
import com.zerotwodev.recall.domain.OnDeviceModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Gemini Nano through ML Kit's Prompt API. Runs in Android's AICore; nothing goes to a server. */
class AndroidOnDeviceModel(private val context: Context) : OnDeviceModel {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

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

    private val _download = MutableStateFlow<ModelDownload>(ModelDownload.Idle)
    override val download: StateFlow<ModelDownload> = _download.asStateFlow()

    override fun startDownload() {
        if (job?.isActive == true) return
        val client = model ?: return
        job = scope.launch {
            // DOWNLOADING too: a download cut short (say, by an app update) is picked up again this way.
            val status = status()
            Log.i(TAG, "Download asked, status $status")
            if (status == ModelStatus.READY) {
                _download.value = ModelDownload.Done
                return@launch
            }
            if (status == ModelStatus.UNAVAILABLE) {
                _download.value = ModelDownload.Failed
                return@launch
            }
            // Android's AI service only fetches the model on unmetered networks, so say so instead of a bare spinner.
            _download.value = if (onMeteredNetwork()) ModelDownload.WaitingForWifi else ModelDownload.Running(null)
            var total = 0L
            try {
                client.download().collect { step ->
                    if (step !is DownloadStatus.DownloadProgress) Log.i(TAG, "Download step: $step")
                    when (step) {
                        is DownloadStatus.DownloadStarted -> {
                            total = step.bytesToDownload
                            _download.value = ModelDownload.Running(null)
                        }
                        is DownloadStatus.DownloadProgress -> _download.value = ModelDownload.Running(
                            if (total > 0) (step.totalBytesDownloaded.toFloat() / total).coerceIn(0f, 1f) else null,
                        )
                        is DownloadStatus.DownloadCompleted -> _download.value = ModelDownload.Done
                        is DownloadStatus.DownloadFailed -> {
                            Log.w(TAG, "Model download failed", step.e)
                            _download.value = ModelDownload.Failed
                        }
                        else -> Unit
                    }
                }
                // The flow can say "completed" while Android is still fetching (a resumed download reports no progress).
                // Keep checking until the model is really there.
                var after = status()
                Log.i(TAG, "Download flow ended, state ${_download.value}, status $after, metered ${onMeteredNetwork()}")
                while (after == ModelStatus.DOWNLOADING || after == ModelStatus.NEEDS_DOWNLOAD) {
                    val waiting = if (onMeteredNetwork()) ModelDownload.WaitingForWifi else ModelDownload.Running(null)
                    if (_download.value !is ModelDownload.Running || waiting !is ModelDownload.Running) _download.value = waiting
                    delay(STATUS_POLL_MS)
                    after = status()
                }
                Log.i(TAG, "Model status now $after")
                _download.value = if (after == ModelStatus.READY) ModelDownload.Done else ModelDownload.Failed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Model download failed", e)
                _download.value = ModelDownload.Failed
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

    private fun onMeteredNetwork(): Boolean = try {
        context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
    } catch (_: SecurityException) {
        false
    }

    private companion object {
        const val TAG = "RecallModel"
        const val STATUS_POLL_MS = 4_000L
    }
}
