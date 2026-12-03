package com.example.data.hardware

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import com.example.domain.DeviceHardwareInfo
import com.example.domain.HardwareTier
import java.io.File

data class RecommendedInferenceDefaults(
    val temperature: Float,
    val maxTokens: Int,
    val contextWindow: Int,
    val systemPrompt: String,
    val threads: Int
)

class HardwareMonitor(private val context: Context) {

    fun getModelsDirectory(): File {
        val dir = File(context.filesDir, "models")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun captureSnapshot(): DeviceHardwareInfo {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val modelsDir = getModelsDirectory()
        val statFs = StatFs(modelsDir.absolutePath)
        val freeStorageBytes = statFs.availableBytes
        val totalStorageBytes = statFs.totalBytes

        val modelsUsedBytes = modelsDir.listFiles()?.sumOf { file ->
            if (file.isFile) file.length() else 0L
        } ?: 0L

        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        val deviceName = if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model"
        }

        val socLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: Build.HARDWARE
        } else {
            Build.HARDWARE
        }

        return DeviceHardwareInfo(
            deviceName = deviceName,
            socOrHardware = socLabel,
            primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2),
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            totalStorageBytes = totalStorageBytes,
            freeStorageBytes = freeStorageBytes,
            modelsStorageUsedBytes = modelsUsedBytes,
            isLowMemory = memInfo.lowMemory
        )
    }

    fun getCurrentProcessMemoryMb(): Float {
        val runtime = Runtime.getRuntime()
        val usedHeapBytes = runtime.totalMemory() - runtime.freeMemory()
        return usedHeapBytes / (1024f * 1024f)
    }

    fun recommendedDefaultsFor(hardware: DeviceHardwareInfo): RecommendedInferenceDefaults {
        val cores = hardware.cpuCores
        return when (hardware.hardwareTier) {
            HardwareTier.LOW -> RecommendedInferenceDefaults(
                temperature = 0.6f,
                maxTokens = 512,
                contextWindow = 1024,
                systemPrompt = "You are LocalMind, a concise, accurate, 100% offline AI assistant running locally on-device.",
                threads = cores.coerceIn(2, 4)
            )
            HardwareTier.MID -> RecommendedInferenceDefaults(
                temperature = 0.7f,
                maxTokens = 1024,
                contextWindow = 2048,
                systemPrompt = "You are LocalMind, a helpful and private AI assistant running 100% offline on the user's device. Be clear, structured, and direct.",
                threads = cores.coerceIn(2, 6)
            )
            HardwareTier.HIGH -> RecommendedInferenceDefaults(
                temperature = 0.7f,
                maxTokens = 2048,
                contextWindow = 4096,
                systemPrompt = "You are LocalMind, a high-precision offline AI assistant running open-weights models locally on-device. Provide thorough, well-structured responses.",
                threads = cores.coerceIn(4, 8)
            )
        }
    }
}
