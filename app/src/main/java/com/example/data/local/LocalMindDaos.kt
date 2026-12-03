package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ModelDao {
    @Query("SELECT * FROM downloaded_models ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<DownloadedModelEntity>>

    @Query("SELECT * FROM downloaded_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getById(modelId: String): DownloadedModelEntity?

    @Query("SELECT * FROM downloaded_models WHERE isLoaded = 1 LIMIT 1")
    fun observeLoadedModel(): Flow<DownloadedModelEntity?>

    @Query("SELECT * FROM downloaded_models WHERE isLoaded = 1 LIMIT 1")
    suspend fun getLoadedModelOnce(): DownloadedModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadedModelEntity)

    @Query("UPDATE downloaded_models SET isLoaded = CASE WHEN modelId = :modelId THEN 1 ELSE 0 END")
    suspend fun setLoadedModel(modelId: String)

    @Query("UPDATE downloaded_models SET isLoaded = 0")
    suspend fun clearLoadedModel()

    @Query("DELETE FROM downloaded_models WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_threads ORDER BY updatedAt DESC")
    fun observeThreads(): Flow<List<ChatThreadEntity>>

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(threadId: Long): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertThread(thread: ChatThreadEntity): Long

    @Query("UPDATE chat_threads SET title = :title, modelId = :modelId, updatedAt = :updatedAt WHERE id = :threadId")
    suspend fun updateThreadMeta(threadId: Long, title: String, modelId: String?, updatedAt: Long)

    @Query("UPDATE chat_threads SET updatedAt = :updatedAt WHERE id = :threadId")
    suspend fun touchThread(threadId: Long, updatedAt: Long)

    @Query("DELETE FROM chat_threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET content = :content, tokensPerSec = :tokensPerSec, tokenCount = :tokenCount, memoryUsageMb = :memoryUsageMb WHERE id = :messageId")
    suspend fun updateMessageStream(
        messageId: Long,
        content: String,
        tokensPerSec: Float,
        tokenCount: Int,
        memoryUsageMb: Float
    )

    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesOnce(threadId: Long): List<ChatMessageEntity>
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM inference_settings WHERE id = 0 LIMIT 1")
    fun observeSettings(): Flow<InferenceSettingsEntity?>

    @Query("SELECT * FROM inference_settings WHERE id = 0 LIMIT 1")
    suspend fun getSettingsOnce(): InferenceSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: InferenceSettingsEntity)
}

@Dao
interface CustomModelDao {
    @Query("SELECT * FROM custom_models ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomModelEntity>>

    @Query("SELECT * FROM custom_models WHERE modelId = :modelId LIMIT 1")
    suspend fun getById(modelId: String): CustomModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomModelEntity)

    @Query("DELETE FROM custom_models WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)
}
