package com.example.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.hardware.HardwareMonitor
import com.example.domain.DownloadStatus
import com.example.domain.ModelCatalog
import com.example.domain.ModelDownloadState
import com.example.domain.ModelSpec
import com.example.services.GgufHeaderInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max

private val Context.localMindPrefs: DataStore<Preferences> by preferencesDataStore(name = "localmind_prefs")

class LocalMindRepository(
    private val context: Context,
    private val database: LocalMindDatabase,
    private val hardwareMonitor: HardwareMonitor
) {
    private val modelDao = database.modelDao()
    private val chatDao = database.chatDao()
    private val settingsDao = database.settingsDao()
    private val customModelDao = database.customModelDao()

    private object PrefKeys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACTIVE_THREAD_ID = longPreferencesKey("active_thread_id")
    }

    val onboardingCompleted: Flow<Boolean> = context.localMindPrefs.data.map { prefs ->
        prefs[PrefKeys.ONBOARDING_COMPLETED] ?: false
    }

    val activeThreadId: Flow<Long?> = context.localMindPrefs.data.map { prefs ->
        prefs[PrefKeys.ACTIVE_THREAD_ID]
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.localMindPrefs.edit { it[PrefKeys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setActiveThreadId(threadId: Long) {
        context.localMindPrefs.edit { it[PrefKeys.ACTIVE_THREAD_ID] = threadId }
    }

    val modelStates: Flow<List<ModelDownloadState>> = combine(
        modelDao.observeAll(),
        customModelDao.observeAll()
    ) { storedList, customList ->
        val storedById = storedList.associateBy { it.modelId }

        val customSpecs = customList.map { custom ->
            val estMb = custom.fileSizeMb.coerceAtLeast(1L)
            val estRam = max(1.2f, (estMb / 1024f) * 1.35f)
            ModelSpec(
                id = custom.modelId,
                name = custom.name,
                family = custom.name.substringBefore(" ").ifBlank { "Custom" },
                parameters = inferParamsFromName(custom.fileName),
                quantization = inferQuantFromName(custom.fileName),
                fileSizeMb = custom.fileSizeMb,
                totalBytes = custom.totalBytes,
                minRamGb = estRam,
                recommendedRamGb = estRam * 1.45f,
                contextLimit = 4096,
                tags = listOf(
                    if (custom.sourceType == "LOCAL_FILE") "Imported" else "Custom URL"
                ),
                description = if (custom.sourceType == "LOCAL_FILE") {
                    "Imported directly from device storage (${custom.fileName})."
                } else {
                    "Added from custom URL (${custom.downloadUrl})."
                },
                downloadUrl = custom.downloadUrl,
                fileName = custom.fileName,
                isCustom = true,
                sourceLabel = if (custom.sourceType == "LOCAL_FILE") "Local File" else "Custom URL"
            )
        }

        (customSpecs + ModelCatalog.curatedModels).map { spec ->
            val stored = storedById[spec.id]
            if (stored == null) {
                ModelDownloadState(spec = spec)
            } else {
                val parsedStatus = runCatching { DownloadStatus.valueOf(stored.status) }
                    .getOrDefault(DownloadStatus.NOT_DOWNLOADED)
                val effectiveStatus = if (parsedStatus == DownloadStatus.DOWNLOADING) {
                    DownloadStatus.PAUSED
                } else {
                    parsedStatus
                }
                val resolvedTotal = stored.totalBytes.takeIf { it > 0 } ?: spec.totalBytes
                ModelDownloadState(
                    spec = spec.copy(
                        fileSizeMb = if (resolvedTotal > 0L) resolvedTotal / (1024L * 1024L) else spec.fileSizeMb,
                        totalBytes = resolvedTotal
                    ),
                    status = effectiveStatus,
                    bytesDownloaded = stored.bytesDownloaded,
                    actualTotalBytes = resolvedTotal,
                    speedMbps = if (effectiveStatus == DownloadStatus.DOWNLOADING) stored.speedMbps else 0f,
                    localFilePath = stored.localFilePath,
                    errorMessage = stored.errorMessage,
                    isLoaded = stored.isLoaded
                )
            }
        }
    }

    val loadedModel: Flow<ModelDownloadState?> = modelStates.map { list ->
        list.firstOrNull { it.isLoaded && it.status == DownloadStatus.COMPLETED }
    }

    val threads: Flow<List<ChatThreadEntity>> = chatDao.observeThreads()

    fun observeMessages(threadId: Long): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessages(threadId)

    suspend fun getMessagesOnce(threadId: Long): List<ChatMessageEntity> =
        chatDao.getMessagesOnce(threadId)

    val settings: Flow<InferenceSettingsEntity> = combine(
        settingsDao.observeSettings(),
        kotlinx.coroutines.flow.flow { emit(hardwareMonitor.captureSnapshot()) }
    ) { saved, hw ->
        saved ?: run {
            val rec = hardwareMonitor.recommendedDefaultsFor(hw)
            InferenceSettingsEntity(
                id = 0,
                temperature = rec.temperature,
                maxTokens = rec.maxTokens,
                contextWindow = rec.contextWindow,
                systemPrompt = rec.systemPrompt,
                threads = rec.threads
            )
        }
    }

    suspend fun ensureSettingsInitialized(): InferenceSettingsEntity {
        val existing = settingsDao.getSettingsOnce()
        if (existing != null) return existing
        val hw = hardwareMonitor.captureSnapshot()
        val rec = hardwareMonitor.recommendedDefaultsFor(hw)
        val entity = InferenceSettingsEntity(
            id = 0,
            temperature = rec.temperature,
            maxTokens = rec.maxTokens,
            contextWindow = rec.contextWindow,
            systemPrompt = rec.systemPrompt,
            threads = rec.threads
        )
        settingsDao.upsertSettings(entity)
        return entity
    }

    suspend fun saveSettings(settings: InferenceSettingsEntity) {
        settingsDao.upsertSettings(settings.copy(id = 0))
    }

    suspend fun resetSettingsToRecommended(): InferenceSettingsEntity {
        val hw = hardwareMonitor.captureSnapshot()
        val rec = hardwareMonitor.recommendedDefaultsFor(hw)
        val entity = InferenceSettingsEntity(
            id = 0,
            temperature = rec.temperature,
            maxTokens = rec.maxTokens,
            contextWindow = rec.contextWindow,
            systemPrompt = rec.systemPrompt,
            threads = rec.threads
        )
        settingsDao.upsertSettings(entity)
        return entity
    }

    suspend fun addCustomUrlModel(url: String, customName: String?): ModelSpec {
        val cleanUrl = url.trim()
        val rawFileName = cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank {
            "custom-model-${System.currentTimeMillis()}.gguf"
        }
        val safeFileName = sanitizeFileName(
            if (rawFileName.endsWith(".gguf", ignoreCase = true)) rawFileName else "$rawFileName.gguf"
        )
        val displayName = customName?.trim()?.takeIf { it.isNotBlank() }
            ?: safeFileName.removeSuffix(".gguf").replace('-', ' ').replace('_', ' ')
        val modelId = "custom-${UUID.randomUUID().toString().take(8)}"

        val entity = CustomModelEntity(
            modelId = modelId,
            name = displayName,
            fileName = "${modelId}_$safeFileName",
            downloadUrl = cleanUrl,
            fileSizeMb = 0L,
            totalBytes = 0L,
            sourceType = "CUSTOM_URL",
            createdAt = System.currentTimeMillis()
        )
        customModelDao.upsert(entity)

        return ModelSpec(
            id = entity.modelId,
            name = entity.name,
            family = entity.name.substringBefore(" ").ifBlank { "Custom" },
            parameters = inferParamsFromName(entity.fileName),
            quantization = inferQuantFromName(entity.fileName),
            fileSizeMb = 0L,
            totalBytes = 0L,
            minRamGb = 2.0f,
            recommendedRamGb = 4.0f,
            contextLimit = 4096,
            tags = listOf("Custom URL"),
            description = "Added from custom URL (${entity.downloadUrl}).",
            downloadUrl = entity.downloadUrl,
            fileName = entity.fileName,
            isCustom = true,
            sourceLabel = "Custom URL"
        )
    }

    suspend fun updateCustomModelSize(modelId: String, totalBytes: Long) {
        val existing = customModelDao.getById(modelId) ?: return
        val mb = (totalBytes / (1024L * 1024L)).coerceAtLeast(1L)
        customModelDao.upsert(
            existing.copy(
                fileSizeMb = mb,
                totalBytes = totalBytes
            )
        )
    }

    suspend fun importLocalGgufFile(uri: Uri): Result<ModelSpec> = withContext(Dispatchers.IO) {
        runCatching {
            val contentResolver = context.contentResolver
            var displayName: String? = null
            var declaredSize = -1L

            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) declaredSize = cursor.getLong(sizeIdx)
                }
            }

            val rawName = displayName?.takeIf { it.isNotBlank() } ?: "imported-model.gguf"
            val snapshot = hardwareMonitor.captureSnapshot()
            if (declaredSize > 0L && snapshot.freeStorageBytes < declaredSize + 64L * 1024L * 1024L) {
                val neededMb = (declaredSize + 64L * 1024L * 1024L) / (1024L * 1024L)
                val availMb = snapshot.freeStorageBytes / (1024L * 1024L)
                throw IllegalStateException(
                    "Insufficient storage: needs $neededMb MB free, only $availMb MB available."
                )
            }

            val modelId = "local-${UUID.randomUUID().toString().take(8)}"
            val safeName = sanitizeFileName(rawName)
            val storedFileName = "${modelId}_$safeName"
            val destFile = File(hardwareMonitor.getModelsDirectory(), storedFileName)

            val copiedBytes = contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        total += read
                    }
                    total
                }
            } ?: throw IllegalStateException("Unable to read selected file from storage.")

            if (copiedBytes <= 0L) {
                destFile.delete()
                throw IllegalStateException("Selected file is empty.")
            }

            val (hasGgufHeader, _) = GgufHeaderInspector.inspect(destFile.absolutePath)
            val hasGgufExt = rawName.endsWith(".gguf", ignoreCase = true)
            if (!hasGgufHeader && !hasGgufExt) {
                destFile.delete()
                throw IllegalStateException("Selected file does not appear to be a .gguf model file.")
            }

            val sizeMb = (copiedBytes / (1024L * 1024L)).coerceAtLeast(1L)
            val friendlyName = rawName.removeSuffix(".gguf").removeSuffix(".GGUF")
                .replace('-', ' ')
                .replace('_', ' ')
                .ifBlank { "Imported GGUF Model" }

            val customEntity = CustomModelEntity(
                modelId = modelId,
                name = friendlyName,
                fileName = storedFileName,
                downloadUrl = "",
                fileSizeMb = sizeMb,
                totalBytes = copiedBytes,
                sourceType = "LOCAL_FILE",
                createdAt = System.currentTimeMillis()
            )
            customModelDao.upsert(customEntity)

            modelDao.upsert(
                DownloadedModelEntity(
                    modelId = modelId,
                    status = DownloadStatus.COMPLETED.name,
                    bytesDownloaded = copiedBytes,
                    totalBytes = copiedBytes,
                    speedMbps = 0f,
                    localFilePath = destFile.absolutePath,
                    errorMessage = null,
                    isLoaded = false,
                    updatedAt = System.currentTimeMillis()
                )
            )

            val estRam = max(1.2f, (sizeMb / 1024f) * 1.35f)
            ModelSpec(
                id = modelId,
                name = friendlyName,
                family = friendlyName.substringBefore(" ").ifBlank { "Local" },
                parameters = inferParamsFromName(rawName),
                quantization = inferQuantFromName(rawName),
                fileSizeMb = sizeMb,
                totalBytes = copiedBytes,
                minRamGb = estRam,
                recommendedRamGb = estRam * 1.45f,
                contextLimit = 4096,
                tags = listOf("Imported"),
                description = "Imported directly from device storage ($rawName).",
                downloadUrl = "",
                fileName = storedFileName,
                isCustom = true,
                sourceLabel = "Local File"
            )
        }
    }

    suspend fun upsertModelProgress(entity: DownloadedModelEntity) {
        modelDao.upsert(entity)
    }

    suspend fun getModelRecord(modelId: String): DownloadedModelEntity? =
        modelDao.getById(modelId)

    suspend fun getLoadedModelOnce(): DownloadedModelEntity? =
        modelDao.getLoadedModelOnce()

    suspend fun setLoadedModel(modelId: String) {
        modelDao.setLoadedModel(modelId)
    }

    suspend fun clearLoadedModel() {
        modelDao.clearLoadedModel()
    }

    suspend fun deleteModelRecord(modelId: String) {
        modelDao.deleteById(modelId)
        customModelDao.deleteById(modelId)
    }

    suspend fun createThread(title: String, modelId: String?): Long {
        val now = System.currentTimeMillis()
        val id = chatDao.insertThread(
            ChatThreadEntity(
                title = title,
                modelId = modelId,
                createdAt = now,
                updatedAt = now
            )
        )
        setActiveThreadId(id)
        return id
    }

    suspend fun updateThreadMeta(threadId: Long, title: String, modelId: String?) {
        chatDao.updateThreadMeta(threadId, title, modelId, System.currentTimeMillis())
    }

    suspend fun deleteThread(threadId: Long) {
        chatDao.deleteThread(threadId)
    }

    suspend fun insertMessage(message: ChatMessageEntity): Long {
        val id = chatDao.insertMessage(message)
        chatDao.touchThread(message.threadId, message.timestamp)
        return id
    }

    suspend fun updateMessageStream(
        messageId: Long,
        content: String,
        tokensPerSec: Float,
        tokenCount: Int,
        memoryUsageMb: Float
    ) {
        chatDao.updateMessageStream(messageId, content, tokensPerSec, tokenCount, memoryUsageMb)
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("""[^A-Za-z0-9._-]"""), "_")

    private fun inferQuantFromName(fileName: String): String {
        val match = Regex("""Q\d_[A-Z0-9_]+|F16|F32|IQ\d_[A-Z0-9_]+""", RegexOption.IGNORE_CASE)
            .find(fileName)
        return match?.value?.uppercase() ?: "GGUF"
    }

    private fun inferParamsFromName(fileName: String): String {
        val match = Regex("""(\d+(?:\.\d+)?[BM])""", RegexOption.IGNORE_CASE)
            .find(fileName)
        return match?.value?.uppercase() ?: "Custom"
    }
}
