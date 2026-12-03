package com.example.services

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.data.hardware.HardwareMonitor
import com.example.data.local.ChatMessageEntity
import com.example.data.local.InferenceSettingsEntity
import com.example.domain.ModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nehuatl.llamacpp.LlamaAndroid
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.random.Random

interface LlamaNativeBridge {
    suspend fun loadModelContext(
        modelPath: String,
        spec: ModelSpec,
        contextWindow: Int,
        threads: Int
    ): Result<GgufContextInfo>

    fun streamCompletion(
        prompt: String,
        history: List<ChatMessageEntity>,
        spec: ModelSpec,
        settings: InferenceSettingsEntity,
        isPreviewMode: Boolean = false
    ): Flow<TokenStreamEvent>

    suspend fun releaseContext()
}

data class GgufContextInfo(
    val modelId: String,
    val isValidGgufHeader: Boolean,
    val ggufVersion: Int,
    val estimatedMemoryMb: Float,
    val isNativeEngineActive: Boolean
)

sealed interface TokenStreamEvent {
    data class Token(
        val delta: String,
        val accumulatedText: String,
        val tokenCount: Int,
        val tokensPerSec: Float,
        val memoryUsageMb: Float
    ) : TokenStreamEvent

    data class Completed(
        val fullText: String,
        val tokenCount: Int,
        val tokensPerSec: Float,
        val memoryUsageMb: Float
    ) : TokenStreamEvent

    data class Error(
        val message: String
    ) : TokenStreamEvent
}

object GgufHeaderInspector {
    private const val GGUF_MAGIC = 0x46554747 // "GGUF" little-endian

    fun inspect(filePath: String?): Pair<Boolean, Int> {
        if (filePath.isNullOrBlank()) return false to 0
        val file = File(filePath)
        if (!file.exists() || file.length() < 8L) return false to 0
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val bytes = ByteArray(8)
                raf.readFully(bytes)
                val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val magic = buf.int
                val version = buf.int
                (magic == GGUF_MAGIC) to version
            }
        }.getOrDefault(false to 0)
    }
}

/**
 * Real native llama.cpp inference service backed by org.nehuatl.llamacpp.LlamaAndroid
 * for all downloaded/imported GGUF models, with a lightweight preview fallback
 * when no local GGUF file path is provided (Preview Engine mode).
 */
class LocalLlmService(
    private val context: Context,
    private val hardwareMonitor: HardwareMonitor
) : LlamaNativeBridge {

    private val llamaAndroid = LlamaAndroid(context.contentResolver)
    private var activeContextId: Int? = null
    private var activeContextInfo: GgufContextInfo? = null
    private var activeModelPath: String? = null
    private val tokenListenerRef = AtomicReference<((String) -> Unit)?>(null)

    override suspend fun loadModelContext(
        modelPath: String,
        spec: ModelSpec,
        contextWindow: Int,
        threads: Int
    ): Result<GgufContextInfo> = withContext(Dispatchers.IO) {
        releaseContext()

        val kvCacheMb = (contextWindow / 1024f) * when (spec.parameters) {
            "360M" -> 42f
            "1.5B" -> 115f
            "2B" -> 148f
            "3B" -> 196f
            "3.8B" -> 230f
            else -> 320f
        }
        val weightsMb = spec.fileSizeMb.coerceAtLeast(100L).toFloat() * 1.08f

        // Preview-only mode when no real file path is given
        if (modelPath.isBlank()) {
            val previewInfo = GgufContextInfo(
                modelId = spec.id,
                isValidGgufHeader = false,
                ggufVersion = 3,
                estimatedMemoryMb = weightsMb + kvCacheMb,
                isNativeEngineActive = false
            )
            activeContextInfo = previewInfo
            activeModelPath = null
            return@withContext Result.success(previewInfo)
        }

        val file = File(modelPath)
        if (!file.exists() || file.length() < 1024L) {
            return@withContext Result.failure(
                IllegalStateException("Model file not found or incomplete on disk.")
            )
        }

        val (validGguf, version) = GgufHeaderInspector.inspect(modelPath)
        if (!validGguf) {
            return@withContext Result.failure(
                IllegalStateException("File is not a valid GGUF model (missing GGUF header). Please delete and re-download.")
            )
        }

        var pfd: ParcelFileDescriptor? = null
        try {
            val fileUri = Uri.fromFile(file)
            pfd = context.contentResolver.openFileDescriptor(fileUri, "r")
                ?: throw IllegalStateException("Cannot open file descriptor for ${file.name}")

            val engineParams = mapOf<String, Any>(
                "model" to fileUri.toString(),
                "model_fd" to pfd.detachFd(),
                "n_ctx" to contextWindow.coerceIn(512, 8192),
                "n_threads" to threads.coerceIn(1, 8),
                "n_gpu_layers" to 0,
                "use_mmap" to true,
                "use_mlock" to false,
                "embedding" to false
            )

            val result = llamaAndroid.startEngine(engineParams) { token ->
                tokenListenerRef.get()?.invoke(token)
            }

            val contextId = (result?.get("contextId") as? Number)?.toInt()
                ?: throw IllegalStateException(
                    (result?.get("error") as? String) ?: "Failed to initialize native llama.cpp context."
                )

            activeContextId = contextId
            activeModelPath = modelPath
            val info = GgufContextInfo(
                modelId = spec.id,
                isValidGgufHeader = true,
                ggufVersion = version,
                estimatedMemoryMb = weightsMb + kvCacheMb,
                isNativeEngineActive = true
            )
            activeContextInfo = info
            Result.success(info)
        } catch (t: Throwable) {
            runCatching { pfd?.close() }
            activeContextId = null
            activeContextInfo = null
            activeModelPath = null
            Result.failure(
                IllegalStateException(
                    t.localizedMessage ?: "Failed to load GGUF model into memory. Try a smaller model."
                )
            )
        }
    }

    override fun streamCompletion(
        prompt: String,
        history: List<ChatMessageEntity>,
        spec: ModelSpec,
        settings: InferenceSettingsEntity,
        isPreviewMode: Boolean
    ): Flow<TokenStreamEvent> {
        if (isPreviewMode) {
            return streamPreviewFallback(prompt, history, spec, settings)
        }
        val ctxId = activeContextId
        val info = activeContextInfo
        if (ctxId != null && info?.isNativeEngineActive == true) {
            return streamNativeCompletion(ctxId, prompt, history, spec, settings)
        }
        return flow {
            emit(
                TokenStreamEvent.Error(
                    "Model weights for ${spec.name} are not loaded in native memory. Tap the model selector at the top to reload."
                )
            )
        }
    }

    private fun streamNativeCompletion(
        contextId: Int,
        prompt: String,
        history: List<ChatMessageEntity>,
        spec: ModelSpec,
        settings: InferenceSettingsEntity
    ): Flow<TokenStreamEvent> = callbackFlow {
        val baseMemoryMb = activeContextInfo?.estimatedMemoryMb
            ?: (spec.fileSizeMb.toFloat() * 1.08f + (settings.contextWindow / 1024f) * 120f)

        val buffer = StringBuilder()
        var tokenCount = 0
        val startNs = System.nanoTime()

        tokenListenerRef.set { delta ->
            if (delta.isNotEmpty()) {
                buffer.append(delta)
                tokenCount += 1
                val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0f).coerceAtLeast(0.05f)
                val tps = tokenCount / elapsedSec
                val memMb = baseMemoryMb + (tokenCount * 0.04f)
                trySend(
                    TokenStreamEvent.Token(
                        delta = delta,
                        accumulatedText = buffer.toString(),
                        tokenCount = tokenCount,
                        tokensPerSec = tps,
                        memoryUsageMb = memMb
                    )
                )
            }
        }

        val job = launch(Dispatchers.IO) {
            try {
                val formattedPrompt = buildFormattedChatPrompt(
                    contextId = contextId,
                    prompt = prompt,
                    history = history,
                    spec = spec,
                    settings = settings
                )

                val completionParams = mapOf<String, Any>(
                    "prompt" to formattedPrompt,
                    "temperature" to settings.temperature.toDouble(),
                    "n_predict" to settings.maxTokens.coerceIn(64, 4096),
                    "n_threads" to settings.threads.coerceIn(1, 8),
                    "top_k" to 40,
                    "top_p" to 0.95,
                    "min_p" to 0.05,
                    "penalty_repeat" to 1.1,
                    "emit_partial_completion" to true,
                    "stop" to listOf(
                        "<|im_end|>",
                        "<|endoftext|>",
                        "<|eot_id|>",
                        "<end_of_turn>",
                        "<|end|>",
                        "</s>",
                        "\nUser:",
                        "\nuser:"
                    )
                )

                val result = llamaAndroid.launchCompletion(contextId, completionParams)
                val errorText = result?.get("error") as? String
                if (!errorText.isNullOrBlank()) {
                    trySend(TokenStreamEvent.Error(errorText))
                } else {
                    val resultText = (result?.get("text") as? String).orEmpty()
                    val finalText = if (buffer.isNotEmpty()) buffer.toString() else resultText
                    val finalClean = cleanTrailingStopTokens(finalText)
                    val totalElapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0f).coerceAtLeast(0.05f)
                    val finalTokens = max(tokenCount, finalClean.split(Regex("\\s+")).size)
                    val finalTps = finalTokens / totalElapsedSec
                    val finalMem = baseMemoryMb + (finalTokens * 0.04f)

                    if (finalClean.isBlank()) {
                        trySend(
                            TokenStreamEvent.Error(
                                "Model returned an empty completion. Try increasing Max Output Tokens or starting a new chat."
                            )
                        )
                    } else {
                        trySend(
                            TokenStreamEvent.Completed(
                                fullText = finalClean,
                                tokenCount = finalTokens,
                                tokensPerSec = finalTps,
                                memoryUsageMb = finalMem
                            )
                        )
                    }
                }
            } catch (t: Throwable) {
                if (buffer.isNotEmpty()) {
                    val totalElapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0f).coerceAtLeast(0.05f)
                    trySend(
                        TokenStreamEvent.Completed(
                            fullText = cleanTrailingStopTokens(buffer.toString()),
                            tokenCount = tokenCount,
                            tokensPerSec = tokenCount / totalElapsedSec,
                            memoryUsageMb = baseMemoryMb + (tokenCount * 0.04f)
                        )
                    )
                } else {
                    trySend(
                        TokenStreamEvent.Error(
                            t.localizedMessage ?: "Native inference failed while generating response."
                        )
                    )
                }
            } finally {
                tokenListenerRef.set(null)
                close()
            }
        }

        awaitClose {
            tokenListenerRef.set(null)
            job.cancel()
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                runCatching { llamaAndroid.stopCompletion(contextId) }
            }
        }
    }.buffer(Channel.UNLIMITED)

    private fun isSyntheticOrErrorAssistantMessage(content: String): Boolean {
        val trimmed = content.trim()
        return trimmed.isEmpty() ||
            trimmed.startsWith("⚠️") ||
            trimmed == "(Generation stopped)" ||
            trimmed.contains("[Preview Engine", ignoreCase = true) ||
            trimmed.contains("No GGUF Weights Loaded", ignoreCase = true) ||
            trimmed.contains("Offline Preview Mode", ignoreCase = true) ||
            trimmed.contains("To get real AI answers from", ignoreCase = true)
    }

    private suspend fun buildFormattedChatPrompt(
        contextId: Int,
        prompt: String,
        history: List<ChatMessageEntity>,
        spec: ModelSpec,
        settings: InferenceSettingsEntity
    ): String {
        // Drop the newly inserted current user message from the tail of history
        val withoutCurrentPrompt = if (
            history.lastOrNull()?.role == "user" &&
            history.lastOrNull()?.content?.trim() == prompt.trim()
        ) {
            history.dropLast(1)
        } else {
            history
        }

        // Remove any synthetic Preview Engine / Error assistant replies along with their preceding user prompt
        val cleanedHistory = mutableListOf<ChatMessageEntity>()
        for (msg in withoutCurrentPrompt) {
            if (msg.content.isBlank()) continue
            if (msg.role == "assistant" && isSyntheticOrErrorAssistantMessage(msg.content)) {
                if (cleanedHistory.lastOrNull()?.role == "user") {
                    cleanedHistory.removeAt(cleanedHistory.lastIndex)
                }
                continue
            }
            if (msg.role == "user" && cleanedHistory.lastOrNull()?.role == "user") {
                cleanedHistory[cleanedHistory.lastIndex] = msg
            } else {
                cleanedHistory.add(msg)
            }
        }
        if (cleanedHistory.lastOrNull()?.role == "user") {
            cleanedHistory.removeAt(cleanedHistory.lastIndex)
        }

        val recentHistory = cleanedHistory.takeLast(8)

        val chatMessages = buildList<Map<String, Any>> {
            val supportsSystem = !spec.family.contains("Gemma", ignoreCase = true)
            if (settings.systemPrompt.isNotBlank() && supportsSystem) {
                add(mapOf("role" to "system", "content" to settings.systemPrompt.trim()))
            }

            recentHistory.forEachIndexed { index, msg ->
                val content = if (!supportsSystem && index == 0 && settings.systemPrompt.isNotBlank() && msg.role == "user") {
                    "${settings.systemPrompt.trim()}\n\n${msg.content}"
                } else {
                    msg.content
                }
                add(mapOf("role" to msg.role, "content" to content))
            }

            val finalUserContent = if (!supportsSystem && recentHistory.isEmpty() && settings.systemPrompt.isNotBlank()) {
                "${settings.systemPrompt.trim()}\n\n$prompt"
            } else {
                prompt
            }
            add(mapOf("role" to "user", "content" to finalUserContent))
        }

        val nativeFormatted = runCatching {
            llamaAndroid.getFormattedChat(contextId, chatMessages, "").firstOrNull()
        }.getOrNull()

        if (!nativeFormatted.isNullOrBlank()) {
            return nativeFormatted
        }

        // Fallback ChatML / Gemma / Llama-3 formatting if GGUF omits chat_template
        return when {
            spec.family.contains("Gemma", ignoreCase = true) -> {
                buildString {
                    chatMessages.forEach { msg ->
                        val role = if (msg["role"] == "assistant") "model" else "user"
                        append("<start_of_turn>$role\n${msg["content"]}<end_of_turn>\n")
                    }
                    append("<start_of_turn>model\n")
                }
            }
            spec.family.contains("Llama", ignoreCase = true) -> {
                buildString {
                    append("<|begin_of_text|>")
                    chatMessages.forEach { msg ->
                        append("<|start_header_id|>${msg["role"]}<|end_header_id|>\n\n${msg["content"]}<|eot_id|>")
                    }
                    append("<|start_header_id|>assistant<|end_header_id|>\n\n")
                }
            }
            else -> {
                buildString {
                    chatMessages.forEach { msg ->
                        append("<|im_start|>${msg["role"]}\n${msg["content"]}<|im_end|>\n")
                    }
                    append("<|im_start|>assistant\n")
                }
            }
        }
    }

    private fun cleanTrailingStopTokens(text: String): String {
        var cleaned = text.trimEnd()
        val stops = listOf(
            "<|im_end|>",
            "<|endoftext|>",
            "<|eot_id|>",
            "<end_of_turn>",
            "<|end|>",
            "</s>"
        )
        for (stop in stops) {
            if (cleaned.endsWith(stop)) {
                cleaned = cleaned.removeSuffix(stop).trimEnd()
            }
        }
        return cleaned
    }

    private fun streamPreviewFallback(
        prompt: String,
        history: List<ChatMessageEntity>,
        spec: ModelSpec,
        settings: InferenceSettingsEntity
    ): Flow<TokenStreamEvent> = flow {
        val hardware = hardwareMonitor.captureSnapshot()
        val baseMemoryMb = activeContextInfo?.estimatedMemoryMb
            ?: (spec.fileSizeMb.toFloat() * 1.08f + (settings.contextWindow / 1024f) * 120f)

        val baseTokensPerSec = when (spec.parameters) {
            "360M" -> 34.0f
            "1.5B" -> 19.5f
            "2B" -> 14.2f
            "3B" -> 10.6f
            "3.8B" -> 8.8f
            else -> 5.1f
        } * (hardware.cpuCores.coerceIn(2, 8) / 6.0f).coerceIn(0.65f, 1.35f)

        val responseText = buildPreviewMessage(prompt, spec, settings)
        val tokens = tokenizeForStreaming(responseText).take(settings.maxTokens.coerceAtLeast(32))
        val buffer = StringBuilder()
        val startNs = System.nanoTime()

        tokens.forEachIndexed { index, token ->
            val targetDelayMs = (1000f / baseTokensPerSec).toLong().coerceIn(18L, 120L)
            delay(max(12L, targetDelayMs + Random.nextLong(-5L, 8L)))

            buffer.append(token)
            val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0f).coerceAtLeast(0.05f)
            val count = index + 1
            emit(
                TokenStreamEvent.Token(
                    delta = token,
                    accumulatedText = buffer.toString(),
                    tokenCount = count,
                    tokensPerSec = count / elapsedSec,
                    memoryUsageMb = baseMemoryMb + (count * 0.04f)
                )
            )
        }

        val totalElapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0f).coerceAtLeast(0.05f)
        val finalCount = tokens.size
        emit(
            TokenStreamEvent.Completed(
                fullText = buffer.toString(),
                tokenCount = finalCount,
                tokensPerSec = finalCount / totalElapsedSec,
                memoryUsageMb = baseMemoryMb + (finalCount * 0.04f)
            )
        )
    }.flowOn(Dispatchers.Default)

    override suspend fun releaseContext() = withContext(Dispatchers.IO) {
        val oldId = activeContextId
        activeContextId = null
        activeContextInfo = null
        activeModelPath = null
        tokenListenerRef.set(null)
        if (oldId != null) {
            runCatching { llamaAndroid.stopCompletion(oldId) }
            runCatching { llamaAndroid.releaseContext(oldId) }
        }
    }

    private fun tokenizeForStreaming(text: String): List<String> {
        val result = mutableListOf<String>()
        val matcher = Regex("""\S+\s*|\n+""").findAll(text)
        for (match in matcher) {
            result.add(match.value)
        }
        return if (result.isEmpty()) listOf(text) else result
    }

    private fun buildPreviewMessage(
        prompt: String,
        spec: ModelSpec,
        settings: InferenceSettingsEntity
    ): String {
        return """
            [Preview Engine — No GGUF Weights Loaded]

            You asked: "${prompt.trim().take(120)}"

            To get real AI answers from ${spec.name}, download a model in **Model Hub** (or import a `.gguf` file). Once downloaded, LocalMind runs genuine on-device `llama.cpp` inference using your current settings (`temp=${"%.2f".format(settings.temperature)}`, `n_ctx=${settings.contextWindow}`, `max_tokens=${settings.maxTokens}`).
        """.trimIndent()
    }
}
