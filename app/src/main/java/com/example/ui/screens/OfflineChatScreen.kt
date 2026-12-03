package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.domain.DownloadStatus
import com.example.domain.ModelDownloadState
import com.example.domain.ModelSpec
import com.example.ui.LiveGenerationMetrics
import com.example.ui.components.OfflineStatusBadge
import com.example.ui.components.formatMbOrGb
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.Rose400
import com.example.ui.theme.Rose500
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OfflineChatScreen(
    activeModelSpec: ModelSpec?,
    isDownloadedModelLoaded: Boolean,
    isModelLoading: Boolean,
    modelError: String?,
    downloadedModels: List<ModelDownloadState>,
    threads: List<ChatThreadEntity>,
    activeThreadId: Long?,
    messages: List<ChatMessageEntity>,
    liveMetrics: LiveGenerationMetrics,
    onDismissModelError: () -> Unit,
    onSelectModel: (ModelDownloadState) -> Unit,
    onActivatePreviewEngine: () -> Unit,
    onGoToModelHub: () -> Unit,
    onNewChat: () -> Unit,
    onSelectThread: (Long) -> Unit,
    onDeleteThread: (Long) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by remember { mutableStateOf("") }
    var showModelDropdown by remember { mutableStateOf(false) }
    var showThreadsSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(messages.lastOrNull()?.content?.length) {
        if (liveMetrics.isGenerating && messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    if (showThreadsSheet) {
        BackHandler { showThreadsSheet = false }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .imePadding()
        ) {
            // Top Chat Header
            Surface(
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { showThreadsSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_threads_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Saved chat threads",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Quick-Switch Model Selector Dropdown
                        Box(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ObsidianElevated,
                                border = BorderStroke(1.dp, ObsidianBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showModelDropdown = true }
                                    .testTag("model_switcher_dropdown")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activeModelSpec?.name ?: "Select Local Model",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        OfflineStatusBadge(
                                            isOfflineReady = isDownloadedModelLoaded,
                                            isPreviewMode = !isDownloadedModelLoaded && activeModelSpec != null,
                                            isLoading = isModelLoading
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = "Switch local model",
                                        tint = TextSecondary
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showModelDropdown,
                                onDismissRequest = { showModelDropdown = false },
                                containerColor = ObsidianCard
                            ) {
                                if (downloadedModels.isEmpty()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "No GGUF files downloaded yet",
                                                color = TextSecondary
                                            )
                                        },
                                        onClick = {
                                            showModelDropdown = false
                                            onGoToModelHub()
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Download,
                                                contentDescription = null,
                                                tint = Emerald400
                                            )
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Use Built-in Preview Engine",
                                                color = Emerald400
                                            )
                                        },
                                        onClick = {
                                            showModelDropdown = false
                                            onActivatePreviewEngine()
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Bolt,
                                                contentDescription = null,
                                                tint = Emerald400
                                            )
                                        }
                                    )
                                } else {
                                    downloadedModels.forEach { downloaded ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = downloaded.spec.name,
                                                        color = if (downloaded.isLoaded) Emerald400 else MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = "${downloaded.spec.parameters} • ${downloaded.spec.quantization}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = TextSecondary
                                                    )
                                                }
                                            },
                                            onClick = {
                                                showModelDropdown = false
                                                onSelectModel(downloaded)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onNewChat,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("new_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddComment,
                                    contentDescription = "New Chat",
                                    tint = Emerald400
                                )
                            }

                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_inference_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Inference Settings",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Live Performance Telemetry Strip
                    HorizontalDivider(color = ObsidianBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = "Tokens per second",
                                tint = if (liveMetrics.isGenerating) Emerald400 else TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${"%.1f".format(liveMetrics.tokensPerSec)} tok/s",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (liveMetrics.isGenerating) Emerald400 else TextSecondary,
                                modifier = Modifier.testTag("live_tokens_per_sec")
                            )
                            if (liveMetrics.isGenerating) {
                                Text(
                                    text = "• ${liveMetrics.tokenCount} tok",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Emerald400
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = "Model memory usage",
                                tint = TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (liveMetrics.memoryUsageMb > 0f) {
                                    "RAM: ${formatMbOrGb(liveMetrics.memoryUsageMb)}"
                                } else {
                                    "RAM: Idle"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.testTag("live_memory_usage")
                            )
                        }
                    }

                    AnimatedVisibility(visible = isModelLoading) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LinearProgressIndicator(
                                color = Emerald400,
                                trackColor = ObsidianElevated,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = modelError != null) {
                if (modelError != null) {
                    Surface(
                        color = RoseContainer,
                        border = BorderStroke(1.dp, Rose500.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Model error",
                                tint = Rose400,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = modelError,
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose400,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissModelError,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = Rose400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Main Chat Messages Area
            if (activeModelSpec == null) {
                NoModelLoadedState(
                    onGoToModelHub = onGoToModelHub,
                    onActivatePreviewEngine = onActivatePreviewEngine,
                    modifier = Modifier.weight(1f)
                )
            } else if (messages.isEmpty()) {
                EmptyChatReadyState(
                    modelSpec = activeModelSpec,
                    onSuggestionTap = { suggestion ->
                        onSendMessage(suggestion)
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatMessageBubble(
                            message = msg,
                            isStreamingThis = liveMetrics.isGenerating &&
                                msg.id == messages.lastOrNull()?.id &&
                                msg.role == "assistant",
                            isModelLoading = isModelLoading
                        )
                    }
                }
            }

            // Bottom Composer + Stop Generating Bar
            Surface(
                color = ObsidianCard,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(visible = liveMetrics.isGenerating) {
                        Button(
                            onClick = onStopGenerating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("stop_generating_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoseContainer,
                                contentColor = Rose400
                            ),
                            border = BorderStroke(1.dp, Rose500.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop Generating",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Stop Generating",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            enabled = activeModelSpec != null,
                            placeholder = {
                                Text(
                                    text = if (activeModelSpec != null) {
                                        "Message ${activeModelSpec.family} offline…"
                                    } else {
                                        "Load a local model to begin…"
                                    },
                                    color = TextMuted
                                )
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianElevated,
                                unfocusedContainerColor = ObsidianElevated,
                                disabledContainerColor = ObsidianElevated.copy(alpha = 0.6f),
                                focusedBorderColor = Emerald500,
                                unfocusedBorderColor = ObsidianBorder,
                                disabledBorderColor = ObsidianBorder,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_message_input")
                        )

                        val canSend = activeModelSpec != null &&
                            inputText.isNotBlank() &&
                            !liveMetrics.isGenerating

                        Surface(
                            shape = CircleShape,
                            color = if (canSend) Emerald500 else ObsidianElevated,
                            border = BorderStroke(
                                1.dp,
                                if (canSend) Emerald500 else ObsidianBorder
                            ),
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canSend) {
                                    val prompt = inputText
                                    inputText = ""
                                    onSendMessage(prompt)
                                }
                                .testTag("send_message_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send message",
                                    tint = if (canSend) Color(0xFF042218) else TextMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showThreadsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThreadsSheet = false },
            containerColor = ObsidianCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Local Chat Threads",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = {
                            onNewChat()
                            showThreadsSheet = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Emerald500,
                            contentColor = Color(0xFF042218)
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = "New Chat",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Chat")
                    }
                }

                if (threads.isEmpty()) {
                    Text(
                        text = "No saved local threads yet. Send a message to create your first offline thread.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                    ) {
                        items(threads, key = { it.id }) { thread ->
                            val isSelected = thread.id == activeThreadId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) EmeraldContainer.copy(alpha = 0.45f) else ObsidianElevated,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Emerald500 else ObsidianBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onSelectThread(thread.id)
                                        showThreadsSheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChatBubbleOutline,
                                            contentDescription = null,
                                            tint = if (isSelected) Emerald400 else TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = thread.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(onClick = { onDeleteThread(thread.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete chat thread",
                                            tint = Rose400,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    isStreamingThis: Boolean,
    isModelLoading: Boolean
) {
    val isUser = message.role == "user"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) EmeraldContainer.copy(alpha = 0.65f) else ObsidianCard,
            border = BorderStroke(
                1.dp,
                if (isUser) Emerald500.copy(alpha = 0.45f) else ObsidianBorder
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Local assistant",
                            tint = Emerald400,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = message.modelName ?: "LocalMind",
                            style = MaterialTheme.typography.labelSmall,
                            color = Emerald400
                        )
                    }
                }

                Text(
                    text = when {
                        message.content.isEmpty() && isStreamingThis && isModelLoading ->
                            "Loading GGUF weights into RAM…"
                        message.content.isEmpty() && isStreamingThis ->
                            "Generating locally…"
                        else -> message.content
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!isUser && message.tokenCount > 0) {
                    Text(
                        text = "${"%.1f".format(message.tokensPerSec)} tok/s • ${message.tokenCount} tok • ${formatMbOrGb(message.memoryUsageMb)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun NoModelLoadedState(
    onGoToModelHub: () -> Unit,
    onActivatePreviewEngine: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianCard,
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldContainer.copy(alpha = 0.6f),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "No model loaded",
                            tint = Emerald400,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Text(
                    text = "No GGUF Model Loaded",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Download an open-weights model in the Model Hub to chat 100% offline, or activate the built-in streaming preview engine to test chat & sliders immediately.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onGoToModelHub,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("empty_chat_open_hub_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald500,
                        contentColor = Color(0xFF042218)
                    )
                ) {
                    Text("Open Model Hub")
                }

                OutlinedButton(
                    onClick = onActivatePreviewEngine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("activate_preview_engine_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Preview Streaming Engine",
                        tint = Emerald400,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Preview Streaming Engine", color = Emerald400)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChatReadyState(
    modelSpec: ModelSpec,
    onSuggestionTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = listOf(
        "Write a Kotlin binary search function",
        "Summarize how GGUF quantization saves RAM",
        "Verify my offline runtime status"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "${modelSpec.name} Ready",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Unlimited private conversations • ${modelSpec.quantization} • Zero internet required",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { suggestion ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianCard,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSuggestionTap(suggestion) }
                    ) {
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.bodySmall,
                            color = Emerald400,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
