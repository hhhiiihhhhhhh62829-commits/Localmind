package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.hardware.HardwareMonitor
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.local.InferenceSettingsEntity
import com.example.data.local.LocalMindDatabase
import com.example.data.local.LocalMindRepository
import com.example.domain.DeviceHardwareInfo
import com.example.domain.DownloadStatus
import com.example.domain.ModelCatalog
import com.example.domain.ModelDownloadState
import com.example.domain.ModelSpec
import com.example.services.DownloadStartResult
import com.example.services.LocalLlmService
import com.example.services.ModelDownloadManager
import com.example.services.TokenStreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class LiveGenerationMetrics(
    val isGenerating: Boolean = false,
    val tokensPerSec: Float = 0f,
    val tokenCount: Int = 0,
    val memoryUsageMb: Float = 0f
)

data class StorageWarningBanner(
    val modelName: String,
    val requiredMb: Long,
    val availableMb: Long
)

private data class StreamingOverlay(
    val messageId: Long,
    val content: String,
    val tokenCount: Int,
    val tokensPerSec: Float,
    val memoryUsageMb: Float
)

@OptIn(ExperimentalCoroutinesApi::class)
class LocalMindViewModel(application: Application) : AndroidViewModel(application) {

    private val hardwareMonitor = HardwareMonitor(application)
    private val database = LocalMindDatabase.getInstance(application)
    private val repository = LocalMindRepository(application, database, hardwareMonitor)
    private val downloadManager = ModelDownloadManager(repository, hardwareMonitor)
    private val llmService = LocalLlmService(application, hardwareMonitor)

    private val _hardwareInfo = MutableStateFlow(hardwareMonitor.captureSnapshot())
    val hardwareInfo: StateFlow<DeviceHardwareInfo> = _hardwareInfo.asStateFlow()

    private val _storageWarning = MutableStateFlow<StorageWarningBanner?>(null)
    val storageWarning: StateFlow<StorageWarningBanner?> = _storageWarning.asStateFlow()

    private val _previewModelSpec = MutableStateFlow<ModelSpec?>(null)
    val previewModelSpec: StateFlow<ModelSpec?> = _previewModelSpec.asStateFlow()

    private val _liveGeneration = MutableStateFlow(LiveGenerationMetrics())
    val liveGeneration: StateFlow<LiveGenerationMetrics> = _liveGeneration.asStateFlow()

    private val _isModelLoading = MutableStateFlow(false)
    val isModelLoading: StateFlow<Boolean> = _isModelLoading.asStateFlow()

    private val _modelLoadError = MutableStateFlow<String?>(null)
    val modelLoadError: StateFlow<String?> = _modelLoadError.asStateFlow()

    private val _selectedHubFilter = MutableStateFlow("All")
    val selectedHubFilter: StateFlow<String> = _selectedHubFilter.asStateFlow()

    private val _hubSearchQuery = MutableStateFlow("")
    val hubSearchQuery: StateFlow<String> = _hubSearchQuery.asStateFlow()

    private val _isImportingFile = MutableStateFlow(false)
    val isImportingFile: StateFlow<Boolean> = _isImportingFile.asStateFlow()

    private val _importFeedback = MutableStateFlow<Pair<Boolean, String>?>(null)
    val importFeedback: StateFlow<Pair<Boolean, String>?> = _importFeedback.asStateFlow()

    private val _streamingOverlay = MutableStateFlow<StreamingOverlay?>(null)

    private var generationJob: Job? = null
    private val loadMutex = Mutex()
    private var loadedNativeKey: String? = null

    val onboardingCompleted: StateFlow<Boolean> = repository.onboardingCompleted
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val modelStates: StateFlow<List<ModelDownloadState>> = combine(
        repository.modelStates,
        downloadManager.liveTelemetry
    ) { dbModels, liveMap ->
        dbModels.map { item ->
            val live = liveMap[item.spec.id]
            if (live != null) {
                item.copy(
                    status = live.status,
                    bytesDownloaded = live.bytesDownloaded,
                    actualTotalBytes = live.totalBytes,
                    speedMbps = live.speedMbps,
                    errorMessage = live.errorMessage
                )
            } else {
                item
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val loadedModel: StateFlow<ModelDownloadState?> = repository.loadedModel
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeChatModelSpec: StateFlow<ModelSpec?> = combine(
        loadedModel,
        previewModelSpec
    ) { loaded, preview ->
        loaded?.spec ?: preview
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val threads: StateFlow<List<ChatThreadEntity>> = repository.threads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeThreadId: StateFlow<Long?> = combine(
        repository.activeThreadId,
        threads
    ) { savedId, allThreads ->
        when {
            savedId != null && allThreads.any { it.id == savedId } -> savedId
            allThreads.isNotEmpty() -> allThreads.first().id
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val dbActiveMessages = activeThreadId
        .flatMapLatest { threadId ->
            if (threadId == null) flowOf(emptyList())
            else repository.observeMessages(threadId)
        }

    val activeMessages: StateFlow<List<ChatMessageEntity>> = combine(
        dbActiveMessages,
        _streamingOverlay
    ) { messages, overlay ->
        if (overlay == null) {
            messages
        } else {
            messages.map { msg ->
                if (msg.id == overlay.messageId) {
                    msg.copy(
                        content = overlay.content,
                        tokenCount = overlay.tokenCount,
                        tokensPerSec = overlay.tokensPerSec,
                        memoryUsageMb = overlay.memoryUsageMb
                    )
                } else {
                    msg
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<InferenceSettingsEntity> = repository.settings
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            run {
                val rec = hardwareMonitor.recommendedDefaultsFor(_hardwareInfo.value)
                InferenceSettingsEntity(
                    id = 0,
                    temperature = rec.temperature,
                    maxTokens = rec.maxTokens,
                    contextWindow = rec.contextWindow,
                    systemPrompt = rec.systemPrompt,
                    threads = rec.threads
                )
            }
        )

    init {
        viewModelScope.launch {
            repository.ensureSettingsInitialized()
            if (repository.getLoadedModelOnce() == null && _previewModelSpec.value == null) {
                val firstCompleted = repository.modelStates.first()
                    .firstOrNull { it.status == DownloadStatus.COMPLETED && !it.localFilePath.isNullOrBlank() }
                if (firstCompleted != null) {
                    repository.setLoadedModel(firstCompleted.spec.id)
                }
            }
            repository.loadedModel
                .distinctUntilChangedBy { m -> m?.let { loaded -> "${loaded.spec.id}|${loaded.localFilePath}|${loaded.status}" } }
                .collectLatest { loaded ->
                    if (loaded != null && !loaded.localFilePath.isNullOrBlank()) {
                        val wasPreview = _previewModelSpec.value != null
                        _previewModelSpec.value = null
                        if (wasPreview) {
                            startCleanThreadIfCurrentHasPreview(loaded.spec.id)
                        }
                        ensureNativeContextLoaded(loaded, repository.ensureSettingsInitialized())
                    } else if (_previewModelSpec.value == null) {
                        loadMutex.withLock {
                            loadedNativeKey = null
                            llmService.releaseContext()
                        }
                    }
                }
        }
    }

    private suspend fun startCleanThreadIfCurrentHasPreview(modelId: String) {
        val currentThreadId = activeThreadId.value ?: return
        val existingMsgs = repository.getMessagesOnce(currentThreadId)
        val hasPreview = existingMsgs.any {
            it.role == "assistant" && (
                it.content.contains("[Preview Engine", ignoreCase = true) ||
                    it.content.contains("No GGUF Weights Loaded", ignoreCase = true)
                )
        }
        if (hasPreview) {
            repository.createThread(
                title = "New Offline Chat",
                modelId = modelId
            )
        }
    }

    private suspend fun ensureNativeContextLoaded(
        state: ModelDownloadState,
        currentSettings: InferenceSettingsEntity
    ): Result<Unit> = loadMutex.withLock {
        val path = state.localFilePath.orEmpty()
        val key = "${state.spec.id}|$path|${currentSettings.contextWindow}|${currentSettings.threads}"
        if (loadedNativeKey == key) {
            return@withLock Result.success(Unit)
        }

        _isModelLoading.value = true
        _modelLoadError.value = null
        return@withLock try {
            val result = llmService.loadModelContext(
                modelPath = path,
                spec = state.spec,
                contextWindow = currentSettings.contextWindow,
                threads = currentSettings.threads
            )
            result.fold(
                onSuccess = { info ->
                    loadedNativeKey = key
                    _liveGeneration.update {
                        it.copy(memoryUsageMb = info.estimatedMemoryMb)
                    }
                    Result.success(Unit)
                },
                onFailure = { err ->
                    loadedNativeKey = null
                    val msg = err.localizedMessage ?: "Failed to load ${state.spec.name}."
                    _modelLoadError.value = msg
                    Result.failure(err)
                }
            )
        } finally {
            _isModelLoading.value = false
        }
    }

    fun ensureReadyForChat() {
        viewModelScope.launch {
            val currentLoaded = repository.getLoadedModelOnce()
            if (currentLoaded == null && _previewModelSpec.value == null) {
                val firstCompleted = repository.modelStates.first()
                    .firstOrNull { it.status == DownloadStatus.COMPLETED && !it.localFilePath.isNullOrBlank() }
                if (firstCompleted != null) {
                    repository.setLoadedModel(firstCompleted.spec.id)
                }
            } else {
                val loadedState = loadedModel.value
                if (loadedState != null && !loadedState.localFilePath.isNullOrBlank()) {
                    ensureNativeContextLoaded(loadedState, repository.ensureSettingsInitialized())
                }
            }
        }
    }

    fun dismissModelError() {
        _modelLoadError.value = null
    }

    fun refreshHardware() {
        _hardwareInfo.value = hardwareMonitor.captureSnapshot()
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.setOnboardingCompleted(true)
        }
    }

    fun setHubFilter(filter: String) {
        _selectedHubFilter.value = filter
    }

    fun setHubSearchQuery(query: String) {
        _hubSearchQuery.value = query
    }

    fun dismissStorageWarning() {
        _storageWarning.value = null
    }

    fun dismissImportFeedback() {
        _importFeedback.value = null
    }

    fun addAndDownloadCustomUrl(url: String, customName: String?) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            _importFeedback.value = false to "Please enter a valid http:// or https:// GGUF URL."
            return
        }
        viewModelScope.launch {
            val spec = repository.addCustomUrlModel(cleanUrl, customName)
            startOrResumeDownload(spec)
            _importFeedback.value = true to "Started downloading ${spec.name}."
        }
    }

    fun importLocalGgufFile(uri: Uri) {
        if (_isImportingFile.value) return
        viewModelScope.launch {
            _isImportingFile.value = true
            _importFeedback.value = null
            val result = repository.importLocalGgufFile(uri)
            _isImportingFile.value = false
            result.onSuccess { spec ->
                refreshHardware()
                if (repository.getLoadedModelOnce() == null) {
                    repository.setLoadedModel(spec.id)
                }
                _importFeedback.value = true to "Imported ${spec.name} (${spec.fileSizeMb} MB) from file manager."
            }.onFailure { err ->
                _importFeedback.value = false to (err.localizedMessage ?: "Failed to import GGUF file.")
            }
        }
    }

    fun startOrResumeDownload(spec: ModelSpec) {
        when (val result = downloadManager.startOrResumeDownload(spec)) {
            DownloadStartResult.Started -> {
                _storageWarning.value = null
            }
            is DownloadStartResult.InsufficientStorage -> {
                _storageWarning.value = StorageWarningBanner(
                    modelName = spec.name,
                    requiredMb = result.requiredMb,
                    availableMb = result.availableMb
                )
            }
        }
        refreshHardware()
    }

    fun pauseDownload(modelId: String) {
        downloadManager.pauseDownload(modelId)
    }

    fun deleteModel(spec: ModelSpec) {
        viewModelScope.launch {
            if (loadedModel.value?.spec?.id == spec.id) {
                stopGeneration()
                loadMutex.withLock {
                    loadedNativeKey = null
                    llmService.releaseContext()
                }
            }
            downloadManager.deleteModel(spec)
            refreshHardware()
        }
    }

    fun loadDownloadedModel(state: ModelDownloadState) {
        if (state.status != DownloadStatus.COMPLETED) return
        viewModelScope.launch {
            stopGeneration()
            val currentSettings = repository.ensureSettingsInitialized()
            _previewModelSpec.value = null
            startCleanThreadIfCurrentHasPreview(state.spec.id)
            repository.setLoadedModel(state.spec.id)
            ensureNativeContextLoaded(state, currentSettings)
        }
    }

    fun activatePreviewEngine(spec: ModelSpec = ModelCatalog.curatedModels.first()) {
        viewModelScope.launch {
            stopGeneration()
            val currentSettings = repository.ensureSettingsInitialized()
            repository.clearLoadedModel()
            loadMutex.withLock {
                loadedNativeKey = null
            }
            _modelLoadError.value = null
            _previewModelSpec.value = spec
            val info = llmService.loadModelContext(
                modelPath = "",
                spec = spec,
                contextWindow = currentSettings.contextWindow,
                threads = currentSettings.threads
            ).getOrNull()
            _liveGeneration.update {
                it.copy(memoryUsageMb = info?.estimatedMemoryMb ?: (spec.fileSizeMb * 1.1f))
            }
        }
    }

    fun startNewChat() {
        stopGeneration()
        viewModelScope.launch {
            val activeSpec = activeChatModelSpec.value
            repository.createThread(
                title = "New Offline Chat",
                modelId = activeSpec?.id
            )
        }
    }

    fun selectThread(threadId: Long) {
        stopGeneration()
        viewModelScope.launch {
            repository.setActiveThreadId(threadId)
        }
    }

    fun deleteThread(threadId: Long) {
        if (activeThreadId.value == threadId) {
            stopGeneration()
        }
        viewModelScope.launch {
            repository.deleteThread(threadId)
        }
    }

    fun sendMessage(promptText: String) {
        val trimmed = promptText.trim()
        if (trimmed.isEmpty() || _liveGeneration.value.isGenerating) return

        val spec = activeChatModelSpec.value ?: return
        val currentLoaded = loadedModel.value
        val isPreview = _previewModelSpec.value != null && currentLoaded == null

        generationJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val currentSettings = repository.ensureSettingsInitialized()
            _modelLoadError.value = null

            var threadId = activeThreadId.value
            if (threadId == null) {
                threadId = repository.createThread(
                    title = trimmed.take(36),
                    modelId = spec.id
                )
            } else {
                val existingMsgs = repository.getMessagesOnce(threadId)
                if (existingMsgs.isEmpty()) {
                    repository.updateThreadMeta(
                        threadId = threadId,
                        title = trimmed.take(36),
                        modelId = spec.id
                    )
                }
            }

            repository.insertMessage(
                ChatMessageEntity(
                    threadId = threadId,
                    role = "user",
                    content = trimmed,
                    timestamp = now,
                    modelName = spec.name
                )
            )

            val history = repository.getMessagesOnce(threadId)
            val assistantMessageId = repository.insertMessage(
                ChatMessageEntity(
                    threadId = threadId,
                    role = "assistant",
                    content = "",
                    timestamp = now + 1L,
                    modelName = spec.name
                )
            )

            _liveGeneration.value = LiveGenerationMetrics(
                isGenerating = true,
                tokensPerSec = 0f,
                tokenCount = 0,
                memoryUsageMb = _liveGeneration.value.memoryUsageMb
            )

            var lastAccumulated = ""
            var lastTokenCount = 0
            var lastTps = 0f
            var lastMem = _liveGeneration.value.memoryUsageMb
            var lastDbWriteMs = 0L
            var terminalHandled = false

            try {
                if (!isPreview && currentLoaded != null) {
                    val loadResult = ensureNativeContextLoaded(currentLoaded, currentSettings)
                    if (loadResult.isFailure) {
                        val errMsg = loadResult.exceptionOrNull()?.localizedMessage
                            ?: "Could not load ${spec.name} into memory."
                        terminalHandled = true
                        repository.updateMessageStream(
                            messageId = assistantMessageId,
                            content = "⚠️ $errMsg",
                            tokensPerSec = 0f,
                            tokenCount = 0,
                            memoryUsageMb = 0f
                        )
                        return@launch
                    }
                }

                llmService.streamCompletion(
                    prompt = trimmed,
                    history = history,
                    spec = spec,
                    settings = currentSettings,
                    isPreviewMode = isPreview
                ).collect { event ->
                    when (event) {
                        is TokenStreamEvent.Token -> {
                            lastAccumulated = event.accumulatedText
                            lastTokenCount = event.tokenCount
                            lastTps = event.tokensPerSec
                            lastMem = event.memoryUsageMb

                            _liveGeneration.value = LiveGenerationMetrics(
                                isGenerating = true,
                                tokensPerSec = event.tokensPerSec,
                                tokenCount = event.tokenCount,
                                memoryUsageMb = event.memoryUsageMb
                            )
                            _streamingOverlay.value = StreamingOverlay(
                                messageId = assistantMessageId,
                                content = event.accumulatedText,
                                tokenCount = event.tokenCount,
                                tokensPerSec = event.tokensPerSec,
                                memoryUsageMb = event.memoryUsageMb
                            )

                            val elapsed = System.currentTimeMillis() - lastDbWriteMs
                            if (elapsed >= 250L) {
                                lastDbWriteMs = System.currentTimeMillis()
                                repository.updateMessageStream(
                                    messageId = assistantMessageId,
                                    content = event.accumulatedText,
                                    tokensPerSec = event.tokensPerSec,
                                    tokenCount = event.tokenCount,
                                    memoryUsageMb = event.memoryUsageMb
                                )
                            }
                        }

                        is TokenStreamEvent.Completed -> {
                            terminalHandled = true
                            _streamingOverlay.value = null
                            _liveGeneration.value = LiveGenerationMetrics(
                                isGenerating = false,
                                tokensPerSec = event.tokensPerSec,
                                tokenCount = event.tokenCount,
                                memoryUsageMb = event.memoryUsageMb
                            )
                            repository.updateMessageStream(
                                messageId = assistantMessageId,
                                content = event.fullText,
                                tokensPerSec = event.tokensPerSec,
                                tokenCount = event.tokenCount,
                                memoryUsageMb = event.memoryUsageMb
                            )
                        }

                        is TokenStreamEvent.Error -> {
                            terminalHandled = true
                            _streamingOverlay.value = null
                            _modelLoadError.value = event.message
                            val persistedText = if (lastAccumulated.isNotBlank()) {
                                lastAccumulated
                            } else {
                                "⚠️ ${event.message}"
                            }
                            _liveGeneration.value = LiveGenerationMetrics(
                                isGenerating = false,
                                tokensPerSec = lastTps,
                                tokenCount = lastTokenCount,
                                memoryUsageMb = lastMem
                            )
                            repository.updateMessageStream(
                                messageId = assistantMessageId,
                                content = persistedText,
                                tokensPerSec = lastTps,
                                tokenCount = lastTokenCount,
                                memoryUsageMb = lastMem
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                if (!terminalHandled) {
                    val savedText = lastAccumulated.ifBlank { "(Generation stopped)" }
                    repository.updateMessageStream(
                        messageId = assistantMessageId,
                        content = savedText,
                        tokensPerSec = lastTps,
                        tokenCount = lastTokenCount,
                        memoryUsageMb = lastMem
                    )
                }
                throw ce
            } catch (t: Throwable) {
                if (!terminalHandled) {
                    val msg = t.localizedMessage ?: "Inference failed unexpectedly."
                    _modelLoadError.value = msg
                    repository.updateMessageStream(
                        messageId = assistantMessageId,
                        content = lastAccumulated.ifBlank { "⚠️ $msg" },
                        tokensPerSec = lastTps,
                        tokenCount = lastTokenCount,
                        memoryUsageMb = lastMem
                    )
                }
            } finally {
                _streamingOverlay.value = null
                _liveGeneration.update { it.copy(isGenerating = false) }
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _streamingOverlay.value = null
        _liveGeneration.update { it.copy(isGenerating = false) }
    }

    fun updateSettings(updated: InferenceSettingsEntity) {
        viewModelScope.launch {
            repository.saveSettings(updated)
            val loaded = loadedModel.value
            if (loaded != null && !_liveGeneration.value.isGenerating) {
                ensureNativeContextLoaded(loaded, updated)
            }
        }
    }

    fun resetSettingsToRecommended() {
        viewModelScope.launch {
            val updated = repository.resetSettingsToRecommended()
            refreshHardware()
            val loaded = loadedModel.value
            if (loaded != null && !_liveGeneration.value.isGenerating) {
                ensureNativeContextLoaded(loaded, updated)
            }
        }
    }
}
