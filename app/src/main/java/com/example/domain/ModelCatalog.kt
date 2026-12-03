package com.example.domain

enum class CompatibilityTier {
    RECOMMENDED,
    MAY_BE_SLOW,
    INSUFFICIENT_RAM
}

enum class DownloadStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    ERROR
}

enum class HardwareTier {
    LOW,
    MID,
    HIGH
}

data class DeviceHardwareInfo(
    val deviceName: String,
    val socOrHardware: String,
    val primaryAbi: String,
    val cpuCores: Int,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val totalStorageBytes: Long,
    val freeStorageBytes: Long,
    val modelsStorageUsedBytes: Long,
    val isLowMemory: Boolean
) {
    val totalRamGb: Float get() = totalRamBytes / (1024f * 1024f * 1024f)
    val availableRamGb: Float get() = availableRamBytes / (1024f * 1024f * 1024f)
    val freeStorageGb: Float get() = freeStorageBytes / (1024f * 1024f * 1024f)
    val totalStorageGb: Float get() = totalStorageBytes / (1024f * 1024f * 1024f)
    val modelsStorageUsedMb: Float get() = modelsStorageUsedBytes / (1024f * 1024f)

    val hardwareTier: HardwareTier
        get() = when {
            totalRamGb >= 7.5f -> HardwareTier.HIGH
            totalRamGb >= 3.8f -> HardwareTier.MID
            else -> HardwareTier.LOW
        }
}

data class ModelSpec(
    val id: String,
    val name: String,
    val family: String,
    val parameters: String,
    val quantization: String,
    val fileSizeMb: Long,
    val totalBytes: Long,
    val minRamGb: Float,
    val recommendedRamGb: Float,
    val contextLimit: Int,
    val tags: List<String>,
    val description: String,
    val downloadUrl: String,
    val fileName: String,
    val isCustom: Boolean = false,
    val sourceLabel: String? = null
)

data class ModelDownloadState(
    val spec: ModelSpec,
    val status: DownloadStatus = DownloadStatus.NOT_DOWNLOADED,
    val bytesDownloaded: Long = 0L,
    val actualTotalBytes: Long = spec.totalBytes,
    val speedMbps: Float = 0f,
    val localFilePath: String? = null,
    val errorMessage: String? = null,
    val isLoaded: Boolean = false
) {
    val progress: Float
        get() = if (actualTotalBytes > 0L) {
            (bytesDownloaded.toFloat() / actualTotalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val downloadedMb: Float get() = bytesDownloaded / (1024f * 1024f)
    val totalMb: Float get() = actualTotalBytes / (1024f * 1024f)
}

object ModelCatalog {
    val curatedModels: List<ModelSpec> = listOf(
        ModelSpec(
            id = "smollm2-360m-q4",
            name = "SmolLM2 360M Instruct",
            family = "SmolLM2",
            parameters = "360M",
            quantization = "Q4_K_M",
            fileSizeMb = 271L,
            totalBytes = 271L * 1024L * 1024L,
            minRamGb = 1.2f,
            recommendedRamGb = 2.0f,
            contextLimit = 4096,
            tags = listOf("Low RAM", "Fast Chat"),
            description = "Ultra-lightweight on-device assistant engineered for instant token generation on any mobile device.",
            downloadUrl = "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf",
            fileName = "SmolLM2-360M-Instruct-Q4_K_M.gguf"
        ),
        ModelSpec(
            id = "qwen25-1.5b-q4",
            name = "Qwen 2.5 1.5B Instruct",
            family = "Qwen 2.5",
            parameters = "1.5B",
            quantization = "Q4_K_M",
            fileSizeMb = 1065L,
            totalBytes = 1065L * 1024L * 1024L,
            minRamGb = 2.5f,
            recommendedRamGb = 4.0f,
            contextLimit = 8192,
            tags = listOf("Fast Chat", "Coding", "Low RAM"),
            description = "Balanced compact powerhouse excelling at structured reasoning, Python/Kotlin snippets, and daily Q&A.",
            downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
        ),
        ModelSpec(
            id = "gemma-2-2b-q4",
            name = "Gemma 2 2B IT",
            family = "Gemma 2",
            parameters = "2B",
            quantization = "Q4_K_M",
            fileSizeMb = 1630L,
            totalBytes = 1630L * 1024L * 1024L,
            minRamGb = 3.4f,
            recommendedRamGb = 5.5f,
            contextLimit = 8192,
            tags = listOf("Fast Chat", "Reasoning"),
            description = "Compact open-weights model tuned for articulate instruction following, summarization, and analysis.",
            downloadUrl = "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf",
            fileName = "gemma-2-2b-it-Q4_K_M.gguf"
        ),
        ModelSpec(
            id = "llama-32-3b-q4",
            name = "Llama 3.2 3B Instruct",
            family = "Llama 3.2",
            parameters = "3B",
            quantization = "Q4_K_M",
            fileSizeMb = 2019L,
            totalBytes = 2019L * 1024L * 1024L,
            minRamGb = 4.2f,
            recommendedRamGb = 6.0f,
            contextLimit = 8192,
            tags = listOf("Fast Chat", "Coding"),
            description = "Mobile-optimized multilingual model delivering crisp reasoning, writing fluency, and tool logic.",
            downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf",
            fileName = "Llama-3.2-3B-Instruct-Q4_K_M.gguf"
        ),
        ModelSpec(
            id = "phi-35-mini-q4",
            name = "Phi-3.5 Mini 3.8B",
            family = "Phi-3.5",
            parameters = "3.8B",
            quantization = "Q4_K_M",
            fileSizeMb = 2393L,
            totalBytes = 2393L * 1024L * 1024L,
            minRamGb = 5.2f,
            recommendedRamGb = 8.0f,
            contextLimit = 8192,
            tags = listOf("Coding", "Reasoning"),
            description = "High-density logic and code reasoning model suited for 8GB+ flagship devices.",
            downloadUrl = "https://huggingface.co/bartowski/Phi-3.5-mini-instruct-GGUF/resolve/main/Phi-3.5-mini-instruct-Q4_K_M.gguf",
            fileName = "Phi-3.5-mini-instruct-Q4_K_M.gguf"
        ),
        ModelSpec(
            id = "mistral-7b-v03-q4",
            name = "Mistral 7B Instruct v0.3",
            family = "Mistral",
            parameters = "7B",
            quantization = "Q4_K_M",
            fileSizeMb = 4372L,
            totalBytes = 4372L * 1024L * 1024L,
            minRamGb = 7.5f,
            recommendedRamGb = 12.0f,
            contextLimit = 8192,
            tags = listOf("Reasoning", "Coding"),
            description = "Full-scale 7B open-weights model for high-RAM tablets and flagship smartphones.",
            downloadUrl = "https://huggingface.co/bartowski/Mistral-7B-Instruct-v0.3-GGUF/resolve/main/Mistral-7B-Instruct-v0.3-Q4_K_M.gguf",
            fileName = "Mistral-7B-Instruct-v0.3-Q4_K_M.gguf"
        )
    )

    fun evaluateCompatibility(
        model: ModelSpec,
        hardware: DeviceHardwareInfo
    ): CompatibilityTier {
        val totalRam = hardware.totalRamGb
        val availRam = hardware.availableRamGb
        return when {
            totalRam < model.minRamGb -> CompatibilityTier.INSUFFICIENT_RAM
            totalRam >= model.recommendedRamGb && availRam >= (model.minRamGb * 0.55f) ->
                CompatibilityTier.RECOMMENDED
            else -> CompatibilityTier.MAY_BE_SLOW
        }
    }

    fun evaluateTierCompatibility(
        minRamGb: Float,
        recommendedRamGb: Float,
        hardware: DeviceHardwareInfo
    ): CompatibilityTier {
        return when {
            hardware.totalRamGb < minRamGb -> CompatibilityTier.INSUFFICIENT_RAM
            hardware.totalRamGb >= recommendedRamGb -> CompatibilityTier.RECOMMENDED
            else -> CompatibilityTier.MAY_BE_SLOW
        }
    }

    fun findById(id: String): ModelSpec? = curatedModels.firstOrNull { it.id == id }
}
