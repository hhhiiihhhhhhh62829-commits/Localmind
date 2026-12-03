package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "downloaded_models")
data class DownloadedModelEntity(
    @PrimaryKey val modelId: String,
    val status: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedMbps: Float,
    val localFilePath: String?,
    val errorMessage: String?,
    val isLoaded: Boolean,
    val updatedAt: Long
)

@Entity(tableName = "chat_threads")
data class ChatThreadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val modelId: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatThreadEntity::class,
            parentColumns = ["id"],
            childColumns = ["threadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("threadId")]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val threadId: Long,
    val role: String, // "user" or "assistant"
    val content: String,
    val timestamp: Long,
    val tokensPerSec: Float = 0f,
    val tokenCount: Int = 0,
    val memoryUsageMb: Float = 0f,
    val modelName: String? = null
)

@Entity(tableName = "inference_settings")
data class InferenceSettingsEntity(
    @PrimaryKey val id: Int = 0,
    val temperature: Float,
    val maxTokens: Int,
    val contextWindow: Int,
    val systemPrompt: String,
    val threads: Int
)

@Entity(tableName = "custom_models")
data class CustomModelEntity(
    @PrimaryKey val modelId: String,
    val name: String,
    val fileName: String,
    val downloadUrl: String,
    val fileSizeMb: Long,
    val totalBytes: Long,
    val sourceType: String, // "CUSTOM_URL" or "LOCAL_FILE"
    val createdAt: Long
)
