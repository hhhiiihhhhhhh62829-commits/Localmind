package com.example.services

import com.example.data.hardware.HardwareMonitor
import com.example.data.local.DownloadedModelEntity
import com.example.data.local.LocalMindRepository
import com.example.domain.DownloadStatus
import com.example.domain.ModelSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ActiveDownloadTelemetry(
    val status: DownloadStatus,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedMbps: Float,
    val errorMessage: String? = null
)

sealed interface DownloadStartResult {
    data object Started : DownloadStartResult
    data class InsufficientStorage(val requiredMb: Long, val availableMb: Long) : DownloadStartResult
}

class ModelDownloadManager(
    private val repository: LocalMindRepository,
    private val hardwareMonitor: HardwareMonitor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _liveTelemetry = MutableStateFlow<Map<String, ActiveDownloadTelemetry>>(emptyMap())
    val liveTelemetry: StateFlow<Map<String, ActiveDownloadTelemetry>> = _liveTelemetry.asStateFlow()

    fun startOrResumeDownload(spec: ModelSpec): DownloadStartResult {
        if (activeJobs[spec.id]?.isActive == true) {
            return DownloadStartResult.Started
        }

        val modelsDir = hardwareMonitor.getModelsDirectory()
        val finalFile = File(modelsDir, spec.fileName)
        val partFile = File(modelsDir, "${spec.fileName}.part")

        if (finalFile.exists() && finalFile.length() > 1024L * 1024L) {
            val (validHeader, _) = GgufHeaderInspector.inspect(finalFile.absolutePath)
            if (validHeader) {
                scope.launch {
                    val existing = repository.getModelRecord(spec.id)
                    val shouldLoad = existing?.isLoaded == true || repository.getLoadedModelOnce() == null
                    repository.upsertModelProgress(
                        DownloadedModelEntity(
                            modelId = spec.id,
                            status = DownloadStatus.COMPLETED.name,
                            bytesDownloaded = finalFile.length(),
                            totalBytes = finalFile.length(),
                            speedMbps = 0f,
                            localFilePath = finalFile.absolutePath,
                            errorMessage = null,
                            isLoaded = shouldLoad,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    if (shouldLoad) {
                        repository.setLoadedModel(spec.id)
                    }
                }
                return DownloadStartResult.Started
            } else {
                finalFile.delete()
            }
        }

        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val remainingBytes = if (spec.totalBytes > 0L) {
            (spec.totalBytes - existingBytes).coerceAtLeast(0L)
        } else {
            256L * 1024L * 1024L
        }
        val snapshot = hardwareMonitor.captureSnapshot()
        val safetyBufferBytes = 128L * 1024L * 1024L

        if (snapshot.freeStorageBytes < remainingBytes + safetyBufferBytes) {
            val requiredMb = (remainingBytes + safetyBufferBytes) / (1024L * 1024L)
            val availableMb = snapshot.freeStorageBytes / (1024L * 1024L)
            return DownloadStartResult.InsufficientStorage(
                requiredMb = requiredMb,
                availableMb = availableMb
            )
        }

        val job = scope.launch {
            var currentBytes = existingBytes
            var totalBytes = spec.totalBytes

            try {
                updateTelemetry(
                    spec.id,
                    ActiveDownloadTelemetry(
                        status = DownloadStatus.DOWNLOADING,
                        bytesDownloaded = currentBytes,
                        totalBytes = totalBytes,
                        speedMbps = 0f
                    )
                )

                fun openResponse(offsetBytes: Long): okhttp3.Response {
                    val req = Request.Builder()
                        .url(spec.downloadUrl)
                        .header("User-Agent", "LocalMind-Android/1.0")
                    if (offsetBytes > 0L) {
                        req.header("Range", "bytes=$offsetBytes-")
                    }
                    return client.newCall(req.build()).execute()
                }

                var response = openResponse(currentBytes)
                if (response.code == 416) {
                    response.close()
                    partFile.delete()
                    currentBytes = 0L
                    response = openResponse(0L)
                }

                response.use { activeResponse ->
                    if (!activeResponse.isSuccessful && activeResponse.code != 206) {
                        val hint = when (activeResponse.code) {
                            401, 403 -> "Access denied or gated model (HTTP ${activeResponse.code})."
                            404 -> "Model file not found at URL (HTTP 404)."
                            else -> "HTTP ${activeResponse.code}: ${activeResponse.message}"
                        }
                        throw IllegalStateException(hint)
                    }

                    val isPartial = activeResponse.code == 206
                    if (!isPartial && currentBytes > 0L) {
                        partFile.delete()
                        currentBytes = 0L
                    }

                    val body = activeResponse.body ?: throw IllegalStateException("Empty download stream")
                    val contentLength = body.contentLength()
                    if (contentLength > 0L) {
                        totalBytes = if (isPartial) currentBytes + contentLength else contentLength
                        if (spec.isCustom) {
                            repository.updateCustomModelSize(spec.id, totalBytes)
                        }
                    }

                    repository.upsertModelProgress(
                        DownloadedModelEntity(
                            modelId = spec.id,
                            status = DownloadStatus.DOWNLOADING.name,
                            bytesDownloaded = currentBytes,
                            totalBytes = totalBytes,
                            speedMbps = 0f,
                            localFilePath = partFile.absolutePath,
                            errorMessage = null,
                            isLoaded = false,
                            updatedAt = System.currentTimeMillis()
                        )
                    )

                    RandomAccessFile(partFile, "rw").use { raf ->
                        raf.seek(currentBytes)
                        val buffer = ByteArray(64 * 1024)
                        val inputStream = body.byteStream()

                        var lastUiTime = System.currentTimeMillis()
                        var bytesInWindow = 0L
                        var lastDbSaveTime = lastUiTime

                        while (isActive) {
                            val read = inputStream.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            currentBytes += read
                            bytesInWindow += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastUiTime
                            if (elapsedMs >= 250L) {
                                val mbps = (bytesInWindow / (1024f * 1024f)) / (elapsedMs / 1000f)
                                updateTelemetry(
                                    spec.id,
                                    ActiveDownloadTelemetry(
                                        status = DownloadStatus.DOWNLOADING,
                                        bytesDownloaded = currentBytes,
                                        totalBytes = totalBytes,
                                        speedMbps = mbps
                                    )
                                )
                                lastUiTime = now
                                bytesInWindow = 0L

                                if (now - lastDbSaveTime >= 1500L) {
                                    repository.upsertModelProgress(
                                        DownloadedModelEntity(
                                            modelId = spec.id,
                                            status = DownloadStatus.DOWNLOADING.name,
                                            bytesDownloaded = currentBytes,
                                            totalBytes = totalBytes,
                                            speedMbps = mbps,
                                            localFilePath = partFile.absolutePath,
                                            errorMessage = null,
                                            isLoaded = false,
                                            updatedAt = now
                                        )
                                    )
                                    lastDbSaveTime = now
                                }
                            }
                        }
                    }

                    if (!isActive) {
                        throw CancellationException("Download paused")
                    }

                    if (finalFile.exists()) finalFile.delete()
                    val renamed = partFile.renameTo(finalFile)
                    val storedPath = if (renamed) finalFile.absolutePath else partFile.absolutePath

                    val (validGguf, _) = GgufHeaderInspector.inspect(storedPath)
                    if (!validGguf) {
                        File(storedPath).delete()
                        throw IllegalStateException(
                            "Downloaded file is not a valid GGUF model (missing GGUF header). Please retry or check URL."
                        )
                    }

                    val existingRecord = repository.getModelRecord(spec.id)
                    val shouldLoad = existingRecord?.isLoaded == true || repository.getLoadedModelOnce() == null
                    repository.upsertModelProgress(
                        DownloadedModelEntity(
                            modelId = spec.id,
                            status = DownloadStatus.COMPLETED.name,
                            bytesDownloaded = currentBytes,
                            totalBytes = currentBytes,
                            speedMbps = 0f,
                            localFilePath = storedPath,
                            errorMessage = null,
                            isLoaded = shouldLoad,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    if (shouldLoad) {
                        repository.setLoadedModel(spec.id)
                    }
                    clearTelemetry(spec.id)
                }
            } catch (ce: CancellationException) {
                val bytesOnDisk = if (partFile.exists()) partFile.length() else currentBytes
                repository.upsertModelProgress(
                    DownloadedModelEntity(
                        modelId = spec.id,
                        status = DownloadStatus.PAUSED.name,
                        bytesDownloaded = bytesOnDisk,
                        totalBytes = totalBytes,
                        speedMbps = 0f,
                        localFilePath = partFile.absolutePath,
                        errorMessage = null,
                        isLoaded = false,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                clearTelemetry(spec.id)
            } catch (e: Exception) {
                val bytesOnDisk = if (partFile.exists()) partFile.length() else currentBytes
                repository.upsertModelProgress(
                    DownloadedModelEntity(
                        modelId = spec.id,
                        status = DownloadStatus.ERROR.name,
                        bytesDownloaded = bytesOnDisk,
                        totalBytes = totalBytes,
                        speedMbps = 0f,
                        localFilePath = partFile.absolutePath,
                        errorMessage = e.localizedMessage ?: "Download interrupted",
                        isLoaded = false,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                clearTelemetry(spec.id)
            } finally {
                activeJobs.remove(spec.id)
            }
        }

        activeJobs[spec.id] = job
        return DownloadStartResult.Started
    }

    fun pauseDownload(modelId: String) {
        activeJobs[modelId]?.cancel()
        activeJobs.remove(modelId)
    }

    suspend fun deleteModel(spec: ModelSpec) {
        pauseDownload(spec.id)
        val modelsDir = hardwareMonitor.getModelsDirectory()
        File(modelsDir, spec.fileName).delete()
        File(modelsDir, "${spec.fileName}.part").delete()
        repository.deleteModelRecord(spec.id)
        clearTelemetry(spec.id)
    }

    private fun updateTelemetry(modelId: String, telemetry: ActiveDownloadTelemetry) {
        _liveTelemetry.update { current -> current + (modelId to telemetry) }
    }

    private fun clearTelemetry(modelId: String) {
        _liveTelemetry.update { current -> current - modelId }
    }
}
