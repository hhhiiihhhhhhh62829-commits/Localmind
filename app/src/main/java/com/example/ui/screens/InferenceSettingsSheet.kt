package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.InferenceSettingsEntity
import com.example.domain.DeviceHardwareInfo
import com.example.domain.HardwareTier
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InferenceSettingsSheet(
    settings: InferenceSettingsEntity,
    hardware: DeviceHardwareInfo,
    onSaveSettings: (InferenceSettingsEntity) -> Unit,
    onResetRecommended: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var temperature by remember(settings) { mutableFloatStateOf(settings.temperature) }
    var maxTokens by remember(settings) { mutableIntStateOf(settings.maxTokens) }
    var contextWindow by remember(settings) { mutableIntStateOf(settings.contextWindow) }
    var systemPrompt by remember(settings) { mutableStateOf(settings.systemPrompt) }

    val tierLabel = when (hardware.hardwareTier) {
        HardwareTier.HIGH -> "High-RAM Tier (${"%.1f".format(hardware.totalRamGb)} GB)"
        HardwareTier.MID -> "Mid-RAM Tier (${"%.1f".format(hardware.totalRamGb)} GB)"
        HardwareTier.LOW -> "Low-RAM Tier (${"%.1f".format(hardware.totalRamGb)} GB)"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianCard,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("inference_settings_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Inference Settings",
                        tint = Emerald400
                    )
                    Column {
                        Text(
                            text = "Inference Settings",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tierLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Emerald400
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close settings",
                        tint = TextSecondary
                    )
                }
            }

            // Temperature Slider
            SettingSliderBlock(
                title = "Temperature",
                valueLabel = String.format("%.2f", temperature),
                helper = "Lower values give focused factual answers; higher values increase creativity.",
                value = temperature,
                valueRange = 0.0f..1.5f,
                onValueChange = {
                    val snapped = (it * 20f).roundToInt() / 20f
                    temperature = snapped
                },
                onValueChangeFinished = {
                    onSaveSettings(
                        settings.copy(
                            temperature = temperature,
                            maxTokens = maxTokens,
                            contextWindow = contextWindow,
                            systemPrompt = systemPrompt
                        )
                    )
                },
                testTag = "temperature_slider"
            )

            // Max Tokens Slider
            SettingSliderBlock(
                title = "Max Output Tokens",
                valueLabel = "$maxTokens tok",
                helper = "Caps the maximum response length per turn.",
                value = maxTokens.toFloat(),
                valueRange = 128f..4096f,
                onValueChange = {
                    maxTokens = ((it / 64f).roundToInt() * 64).coerceIn(128, 4096)
                },
                onValueChangeFinished = {
                    onSaveSettings(
                        settings.copy(
                            temperature = temperature,
                            maxTokens = maxTokens,
                            contextWindow = contextWindow,
                            systemPrompt = systemPrompt
                        )
                    )
                },
                testTag = "max_tokens_slider"
            )

            // Context Window Slider
            SettingSliderBlock(
                title = "Context Window (n_ctx)",
                valueLabel = "$contextWindow tok",
                helper = "Larger context retains longer conversations but consumes extra RAM.",
                value = contextWindow.toFloat(),
                valueRange = 512f..8192f,
                onValueChange = {
                    contextWindow = ((it / 512f).roundToInt() * 512).coerceIn(512, 8192)
                },
                onValueChangeFinished = {
                    onSaveSettings(
                        settings.copy(
                            temperature = temperature,
                            maxTokens = maxTokens,
                            contextWindow = contextWindow,
                            systemPrompt = systemPrompt
                        )
                    )
                },
                testTag = "context_window_slider"
            )

            // System Prompt Customization
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianElevated,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "System Prompt",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val presets = listOf(
                        "Assistant" to "You are LocalMind, a helpful and private AI assistant running 100% offline on the user's device. Be clear, structured, and direct.",
                        "Coder" to "You are an offline senior software engineer. Provide clean, idiomatic code with concise edge-case explanations.",
                        "Concise" to "You are LocalMind, a concise offline assistant. Answer in crisp bullet points under 100 words unless asked for details."
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEach { (label, promptValue) ->
                            val isSelected = systemPrompt == promptValue
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    systemPrompt = promptValue
                                    onSaveSettings(
                                        settings.copy(
                                            temperature = temperature,
                                            maxTokens = maxTokens,
                                            contextWindow = contextWindow,
                                            systemPrompt = promptValue
                                        )
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianCard,
                                    selectedContainerColor = EmeraldContainer,
                                    labelColor = TextSecondary,
                                    selectedLabelColor = Emerald400
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = ObsidianBorder,
                                    selectedBorderColor = Emerald500.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = systemPrompt,
                        onValueChange = { systemPrompt = it },
                        minLines = 3,
                        maxLines = 5,
                        placeholder = {
                            Text("Customize offline system instructions…", color = TextMuted)
                        },
                        shape = RoundedCornerShape(12.dp),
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
                            .testTag("system_prompt_input")
                    )
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetRecommended,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("reset_recommended_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Reset to Recommended",
                        tint = Emerald400,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Reset to Recommended",
                        style = MaterialTheme.typography.labelMedium,
                        color = Emerald400
                    )
                }

                Button(
                    onClick = {
                        onSaveSettings(
                            settings.copy(
                                temperature = temperature,
                                maxTokens = maxTokens,
                                contextWindow = contextWindow,
                                systemPrompt = systemPrompt
                            )
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("apply_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Emerald500,
                        contentColor = Color(0xFF042218)
                    )
                ) {
                    Text(
                        text = "Apply",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingSliderBlock(
    title: String,
    valueLabel: String,
    helper: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = Emerald400,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Slider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                colors = SliderDefaults.colors(
                    thumbColor = Emerald400,
                    activeTrackColor = Emerald500,
                    inactiveTrackColor = ObsidianCard
                ),
                modifier = Modifier.testTag(testTag)
            )

            Text(
                text = helper,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
