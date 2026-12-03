package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DeviceHardwareInfo
import com.example.domain.DownloadStatus
import com.example.domain.ModelCatalog
import com.example.domain.ModelDownloadState
import com.example.domain.ModelSpec
import com.example.ui.StorageWarningBanner
import com.example.ui.components.CompatibilityBadge
import com.example.ui.components.TagPill
import com.example.ui.components.formatMbDecimal
import com.example.ui.components.formatMbOrGb
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberContainer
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

@Composable
fun ModelHubScreen(
    models: List<ModelDownloadState>,
    hardware: DeviceHardwareInfo,
    selectedFilter: String,
    searchQuery: String,
    storageWarning: StorageWarningBanner?,
    isImportingFile: Boolean,
    importFeedback: Pair<Boolean, String>?,
    onSelectFilter: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onDismissStorageWarning: () -> Unit,
    onDismissImportFeedback: () -> Unit,
    onAddCustomUrl: (url: String, name: String?) -> Unit,
    onImportLocalFile: (Uri) -> Unit,
    onDownloadOrResume: (ModelSpec) -> Unit,
    onPauseDownload: (String) -> Unit,
    onDeleteModel: (ModelSpec) -> Unit,
    onLoadAndOpenChat: (ModelDownloadState) -> Unit,
    modifier: Modifier = Modifier
) {
    val filterOptions = listOf("All", "Fast Chat", "Coding", "Low RAM", "Reasoning", "Downloaded")
    var pendingDeleteSpec by remember { mutableStateOf<ModelSpec?>(null) }
    var showCustomUrlDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportLocalFile(uri)
        }
    }

    val filteredModels = remember(models, selectedFilter, searchQuery) {
        models.filter { state ->
            val matchesFilter = when (selectedFilter) {
                "All" -> true
                "Downloaded" -> state.status == DownloadStatus.COMPLETED
                else -> state.spec.tags.contains(selectedFilter)
            }
            val matchesQuery = searchQuery.isBlank() ||
                state.spec.name.contains(searchQuery, ignoreCase = true) ||
                state.spec.description.contains(searchQuery, ignoreCase = true) ||
                state.spec.tags.any { it.contains(searchQuery, ignoreCase = true) }
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Model Hub",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Download curated models, paste a direct GGUF link, or import a .gguf file from your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            item {
                StorageSummaryCard(hardware = hardware)
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showCustomUrlDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_custom_url_dialog_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Download from GGUF URL",
                            tint = Emerald400,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Paste URL",
                            style = MaterialTheme.typography.labelLarge,
                            color = Emerald400
                        )
                    }

                    OutlinedButton(
                        onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                        enabled = !isImportingFile,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_local_file_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        if (isImportingFile) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Emerald400,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Importing…",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "Import GGUF from File Manager",
                                tint = Emerald400,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Choose File",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = importFeedback != null) {
                    importFeedback?.let { (isSuccess, message) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSuccess) EmeraldContainer.copy(alpha = 0.65f) else RoseContainer,
                            border = BorderStroke(
                                1.dp,
                                if (isSuccess) Emerald500.copy(alpha = 0.5f) else Rose500.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_feedback_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSuccess) Icons.Rounded.CheckCircleOutline else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (isSuccess) Emerald400 else Rose400,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismissImportFeedback) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss message",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = storageWarning != null) {
                    storageWarning?.let { warning ->
                        StorageWarningCard(
                            warning = warning,
                            onDismiss = onDismissStorageWarning
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = "Search Gemma, Llama, Qwen, Phi-3.5…",
                                color = TextMuted
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search models",
                                tint = TextSecondary
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ObsidianCard,
                            unfocusedContainerColor = ObsidianCard,
                            focusedBorderColor = Emerald500,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("model_hub_search_input")
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filterOptions) { option ->
                            val selected = selectedFilter == option
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectFilter(option) },
                                label = {
                                    Text(
                                        text = option,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianCard,
                                    selectedContainerColor = EmeraldContainer,
                                    labelColor = TextSecondary,
                                    selectedLabelColor = Emerald400
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = ObsidianBorder,
                                    selectedBorderColor = Emerald500.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.testTag("filter_chip_${option.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }

            if (filteredModels.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ObsidianCard,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "No matching models",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Try clearing your search or switching back to All models.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredModels, key = { it.spec.id }) { state ->
                    ModelCatalogCard(
                        state = state,
                        hardware = hardware,
                        onDownloadOrResume = { onDownloadOrResume(state.spec) },
                        onPauseDownload = { onPauseDownload(state.spec.id) },
                        onDeleteRequest = { pendingDeleteSpec = state.spec },
                        onLoadAndOpenChat = { onLoadAndOpenChat(state) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCustomUrlDialog) {
        CustomUrlDownloadDialog(
            onDismiss = { showCustomUrlDialog = false },
            onConfirm = { url, name ->
                onAddCustomUrl(url, name)
                showCustomUrlDialog = false
            }
        )
    }

    pendingDeleteSpec?.let { spec ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSpec = null },
            containerColor = ObsidianCard,
            title = {
                Text(
                    text = "Delete ${spec.name}?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                val sizeCopy = if (spec.fileSizeMb > 0L) {
                    " (${formatMbOrGb(spec.fileSizeMb.toFloat())})"
                } else {
                    ""
                }
                Text(
                    text = "This removes the local GGUF weights file$sizeCopy and frees up internal storage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteModel(spec)
                        pendingDeleteSpec = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Rose500)
                ) {
                    Text("Delete Weights")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSpec = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CustomUrlDownloadDialog(
    onDismiss: () -> Unit,
    onConfirm: (url: String, name: String?) -> Unit
) {
    var urlInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    val isValidUrl = urlInput.trim().startsWith("http://", ignoreCase = true) ||
        urlInput.trim().startsWith("https://", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = {
            Text(
                text = "Download GGUF from URL",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Paste a direct Hugging Face or HTTP/HTTPS link to a .gguf model file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Direct .gguf URL") },
                    placeholder = {
                        Text(
                            "https://huggingface.co/.../model-Q4_K_M.gguf",
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianElevated,
                        unfocusedContainerColor = ObsidianElevated,
                        focusedBorderColor = Emerald500,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_model_url_input")
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Display Name (Optional)") },
                    placeholder = { Text("Auto-detected from file name", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ObsidianElevated,
                        unfocusedContainerColor = ObsidianElevated,
                        focusedBorderColor = Emerald500,
                        unfocusedBorderColor = ObsidianBorder,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_model_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(urlInput.trim(), nameInput.trim().ifBlank { null }) },
                enabled = isValidUrl,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald500,
                    contentColor = Color(0xFF042218)
                ),
                modifier = Modifier.testTag("confirm_custom_url_button")
            ) {
                Text("Download")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun StorageSummaryCard(hardware: DeviceHardwareInfo) {
    val isLowStorage = hardware.freeStorageGb < 2.5f
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianCard,
        border = BorderStroke(
            1.dp,
            if (isLowStorage) Amber400.copy(alpha = 0.45f) else ObsidianBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isLowStorage) AmberContainer else ObsidianElevated,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = "Device storage",
                            tint = if (isLowStorage) Amber400 else Emerald400,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "${"%.2f".format(hardware.freeStorageGb)} GB Free Storage",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isLowStorage) Amber400 else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Models stored locally: ${formatMbDecimal(hardware.modelsStorageUsedMb)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            if (isLowStorage) {
                TagPill(text = "Low Disk", accent = false)
            } else {
                TagPill(text = "${"%.1f".format(hardware.totalRamGb)} GB RAM", accent = true)
            }
        }
    }
}

@Composable
private fun StorageWarningCard(
    warning: StorageWarningBanner,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = RoseContainer,
        border = BorderStroke(1.dp, Rose500.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("storage_warning_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Insufficient storage warning",
                tint = Rose400,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Insufficient Storage Space",
                    style = MaterialTheme.typography.titleSmall,
                    color = Rose400
                )
                Text(
                    text = "${warning.modelName} needs ${formatMbOrGb(warning.requiredMb.toFloat())} free (including safety buffer), but only ${formatMbOrGb(warning.availableMb.toFloat())} is available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss warning",
                    tint = Rose400
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCatalogCard(
    state: ModelDownloadState,
    hardware: DeviceHardwareInfo,
    onDownloadOrResume: () -> Unit,
    onPauseDownload: () -> Unit,
    onDeleteRequest: () -> Unit,
    onLoadAndOpenChat: () -> Unit
) {
    val spec = state.spec
    val compatibility = ModelCatalog.evaluateCompatibility(spec, hardware)
    val insufficientSpace = hardware.freeStorageBytes < (spec.totalBytes - state.bytesDownloaded).coerceAtLeast(0L)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianCard,
        border = BorderStroke(
            width = if (state.isLoaded) 1.5.dp else 1.dp,
            color = if (state.isLoaded) Emerald500 else ObsidianBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("model_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top title + Compatibility Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${spec.parameters} • ${spec.quantization} • GGUF",
                        style = MaterialTheme.typography.labelMedium,
                        color = Emerald400
                    )
                }
                CompatibilityBadge(tier = compatibility)
            }

            Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            // Specs Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SpecCell(
                        label = "FILE SIZE",
                        value = if (spec.fileSizeMb > 0L) formatMbOrGb(spec.fileSizeMb.toFloat()) else "Detecting…"
                    )
                    SpecCell(label = "MIN RAM", value = "${"%.1f".format(spec.minRamGb)} GB")
                    SpecCell(label = "MAX CTX", value = "${spec.contextLimit / 1024}K")
                }
            }

            // Use-case tags
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                spec.tags.forEach { tag ->
                    TagPill(text = tag, accent = spec.isCustom)
                }
                if (insufficientSpace && state.status != DownloadStatus.COMPLETED && spec.fileSizeMb > 0L) {
                    TagPill(text = "Needs ${formatMbOrGb(spec.fileSizeMb.toFloat())} Free")
                }
            }

            // Download Progress / Controls
            when (state.status) {
                DownloadStatus.NOT_DOWNLOADED -> {
                    Button(
                        onClick = onDownloadOrResume,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("download_button_${spec.id}"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Emerald500,
                            contentColor = Color(0xFF042218)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download ${spec.name}",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val sizeSuffix = if (spec.fileSizeMb > 0L) " (${formatMbOrGb(spec.fileSizeMb.toFloat())})" else ""
                        Text(
                            text = "Download$sizeSuffix",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                DownloadStatus.DOWNLOADING,
                DownloadStatus.PAUSED,
                DownloadStatus.ERROR -> {
                    val hasKnownTotal = state.actualTotalBytes > 0L
                    val pct = (state.progress * 100f).toInt().coerceIn(0, 100)
                    val isDownloading = state.status == DownloadStatus.DOWNLOADING

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hasKnownTotal) {
                                    "${formatMbDecimal(state.downloadedMb)} / ${formatMbDecimal(state.totalMb)} ($pct%)"
                                } else {
                                    "${formatMbDecimal(state.downloadedMb)} downloaded"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    isDownloading && state.speedMbps > 0f ->
                                        "${"%.1f".format(state.speedMbps)} MB/s"
                                    isDownloading -> "Connecting…"
                                    state.status == DownloadStatus.ERROR -> "Error"
                                    else -> "Paused"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.status == DownloadStatus.ERROR) Rose400 else Emerald400
                            )
                        }

                        if (hasKnownTotal) {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = if (state.status == DownloadStatus.ERROR) Rose500 else Emerald500,
                                trackColor = ObsidianElevated,
                                strokeCap = StrokeCap.Round
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = if (state.status == DownloadStatus.ERROR) Rose500 else Emerald500,
                                trackColor = ObsidianElevated,
                                strokeCap = StrokeCap.Round
                            )
                        }

                        if (state.status == DownloadStatus.ERROR && !state.errorMessage.isNullOrBlank()) {
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose400
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isDownloading) {
                                OutlinedButton(
                                    onClick = onPauseDownload,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("pause_button_${spec.id}"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ObsidianBorder)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = "Pause download",
                                        tint = Amber400,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pause", color = MaterialTheme.colorScheme.onSurface)
                                }
                            } else {
                                Button(
                                    onClick = onDownloadOrResume,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("resume_button_${spec.id}"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Emerald500,
                                        contentColor = Color(0xFF042218)
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Resume download",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Resume")
                                }
                            }

                            OutlinedButton(
                                onClick = onDeleteRequest,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("delete_partial_button_${spec.id}"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Rose500.copy(alpha = 0.4f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete download",
                                    tint = Rose400,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                DownloadStatus.COMPLETED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onLoadAndOpenChat,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("load_model_button_${spec.id}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isLoaded) EmeraldContainer else Emerald500,
                                contentColor = if (state.isLoaded) Emerald400 else Color(0xFF042218)
                            )
                        ) {
                            Icon(
                                imageVector = if (state.isLoaded) Icons.Rounded.Check else Icons.Rounded.Bolt,
                                contentDescription = if (state.isLoaded) "Active in Chat" else "Load Model",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isLoaded) "Loaded • Open Chat" else "Load in Chat",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = onDeleteRequest,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("delete_model_button_${spec.id}"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Rose500.copy(alpha = 0.4f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete model weights",
                                tint = Rose400,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecCell(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
